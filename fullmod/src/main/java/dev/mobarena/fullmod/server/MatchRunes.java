package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.combat.api.stat.StatBlock;
import dev.mobarena.fullmod.match.RuneBook;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Personal templates persist in player data. Choices and effects live in just this room's round. */
final class MatchRunes {
    private static AttachmentType<RuneTemplates> templates;
    private final Map<UUID, Page> pages = new HashMap<>();

    private static final class Page {
        final boolean bot;
        final String recommended;
        boolean locked;
        String code;
        RuneEffects effects;

        Page(MatchDraft.Seat seat, RuneTemplates saved) {
            locked = bot = seat.bot;
            recommended = RuneBook.recommend(seat.hero, seat.lane);
            choose(saved.select(recommended));
        }

        void choose(String value) {
            if (value.equals(code)) return;
            code = value;
            effects = new RuneEffects(code);
        }
    }

    static void register() {
        if (templates == null) templates = AttachmentRegistry.create(HeroKit.id("rune_templates"),
                b -> b.persistent(RuneTemplates.CODEC).copyOnDeath());
    }

    private static RuneTemplates saved(ServerPlayer player) {
        return player.getAttachedOrElse(templates, RuneTemplates.EMPTY);
    }

    void prepare(MatchDraft draft, List<ServerPlayer> players) {
        pages.clear();
        var personal = new HashMap<UUID, RuneTemplates>();
        for (var player : players) personal.put(player.getUUID(), saved(player));
        for (var seat : draft.seats.values()) {
            var settings = seat.bot ? RuneTemplates.EMPTY : personal.getOrDefault(seat.id, RuneTemplates.EMPTY);
            pages.put(seat.id, new Page(seat, settings));
        }
    }

    boolean ready() {
        return !pages.isEmpty() && pages.values().stream().allMatch(page -> page.locked);
    }

    String act(ServerPlayer player, String action, String value) {
        var page = pages.get(player.getUUID());
        if (page == null || page.bot) return "没有可编辑的符文页";
        if (page.locked) return "本局符文已锁定";
        switch (action) {
            case "rune_edit", "rune_lock" -> {
                if (!RuneBook.valid(value)) return "符文组合无效";
                page.choose(value);
                page.locked = action.equals("rune_lock");
            }
            case "rune_save" -> {
                if (value.isEmpty()) return "请选择模板位置";
                int slot = value.charAt(0) - '0';
                String code = value.substring(1);
                if (slot < 0 || slot >= RuneBook.SLOTS || !RuneBook.valid(code)) return "无法保存此符文组合";
                player.setAttached(templates, saved(player).save(slot, code));
                page.choose(code);
                return "已保存到模板 " + (slot + 1);
            }
            case "rune_default" -> {
                int slot = value.equals("-1") ? -1
                        : value.length() == 1 && value.charAt(0) >= '0' ? value.charAt(0) - '0' : -2;
                var current = saved(player);
                if (slot != -1 && (slot < 0 || slot >= RuneBook.SLOTS || current.pages().get(slot).isEmpty()))
                    return "请先保存模板";
                player.setAttached(templates, current.use(slot));
                return slot == -1 ? "以后默认使用推荐符文" : "以后默认使用模板 " + (slot + 1);
            }
            default -> { }
        }
        return "";
    }

    void write(ServerPlayer player, JsonObject json) {
        var page = pages.get(player.getUUID());
        if (page == null || page.bot) return;
        var settings = saved(player);
        var data = new JsonObject();
        var slots = new JsonArray();
        settings.pages().forEach(slots::add);
        data.add("templates", slots);
        data.addProperty("defaultSlot", settings.defaultSlot());
        data.addProperty("code", page.code);
        data.addProperty("recommended", page.recommended);
        data.addProperty("locked", page.locked);
        int ready = 0, total = 0;
        for (var other : pages.values()) if (!other.bot) {
            if (other.locked) ready++;
            total++;
        }
        data.addProperty("ready", ready);
        data.addProperty("total", total);
        json.add("runes", data);
    }

    String keystone(UUID id) {
        var page = pages.get(id);
        return page == null ? "" : page.effects.stone.name();
    }

    int path(UUID id) {
        var page = pages.get(id);
        return page == null ? -1 : page.code.charAt(0) - '0';
    }

    int key(UUID id) {
        var page = pages.get(id);
        return page == null ? -1 : page.code.charAt(1) - '0';
    }

    JsonObject buff(UUID id, int now) {
        var page = pages.get(id);
        if (page == null || page.effects.layers(now) == 0) return null;
        var effect = page.effects;
        var row = new JsonObject();
        row.addProperty("id", "rune_" + path(id));
        row.addProperty("name", effect.stone.name() + (effect.layers(now) > 1 ? " ×" + effect.layers(now) : ""));
        row.addProperty("description", effect.stone.description());
        row.addProperty("seconds", (effect.remaining(now) + 19) / 20);
        return row;
    }

    void writeBuff(ServerPlayer player, JsonObject json, int now) {
        JsonObject active = buff(player.getUUID(), now);
        if (active == null) return;
        if (!json.has("buffs")) json.add("buffs", new JsonArray());
        json.getAsJsonArray("buffs").add(active);
    }

    static void applyStats(ServerPlayer player, StatBlock stats) {
        stats.clearSourcePrefix(RuneEffects.SOURCE);
        if (!MatchParticipant.saved(player)) return;
        var room = MatchRooms.room(player);
        if (room == null || !room.active() || room.level() != player.level()) return;
        var page = room.runes().pages.get(player.getUUID());
        if (page != null) page.effects.apply(stats, room.age());
    }

    /** Hook runs during a native health write. Do not heal or change attributes on that call stack. */
    void hit(MatchRoom room, ServerPlayer attacker, LivingEntity target) {
        if (attacker == null || !(target instanceof ServerPlayer victim)
                || attacker == victim || room.side(victim) != 1 - room.side(attacker)) return;
        Page source = pages.get(attacker.getUUID()), destination = pages.get(victim.getUUID());
        if (source == null || destination == null) return;
        boolean low = victim.getHealth() < victim.getMaxHealth() * .5;
        if (alive(attacker)) source.effects.hit(room.age(), true, low);
        if (alive(victim)) destination.effects.hit(room.age(), false, low);
    }

    private static boolean alive(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !MatchParticipant.waiting(player);
    }

    void tick(MatchRoom room) {
        int now = room.age();
        var players = room.players();
        for (var player : players) {
            if (player.level() != room.level()) continue;
            var page = pages.get(player.getUUID());
            if (page == null) continue;
            var effect = page.effects;
            if (!alive(player)) {
                effect.died();
                continue;
            }
            if (effect.expire(now)) MatchEconomy.refresh(player);
            if (effect.consume()) {
                MatchEconomy.refresh(player);
                switch (effect.stone.id()) {
                    case "echo" -> ArenaServer.heal(player, player, .03 * player.getMaxHealth());
                    case "renewal" -> ArenaServer.heal(player, player, .06 * player.getMaxHealth());
                    case "tide" -> {
                        var combat = ArenaServer.combat(player);
                        if (combat == null) break;
                        var resource = ArenaJson.str(ArenaJson.obj(combat.hero, "resource"), "type", "");
                        if (resource.equals("mana") || resource.equals("energy"))
                            combat.resource(.06 * combat.maximumResource());
                    }
                    case "resonance" -> {
                        shield(player, player);
                        var ally = weakest(room, players, player, false);
                        if (ally != null) shield(player, ally);
                    }
                }
                particles(room, players, player, switch (path(player.getUUID())) {
                    case 0 -> ParticleTypes.WAX_ON;
                    case 1 -> ParticleTypes.CRIT;
                    case 2 -> ParticleTypes.ENCHANT;
                    case 3 -> ParticleTypes.HAPPY_VILLAGER;
                    default -> ParticleTypes.END_ROD;
                });
            }
            if (now % 5 == 0 && effect.canHeal(now)) {
                var recipient = weakest(room, players, player, true);
                if (recipient != null && recipient.getHealth() < recipient.getMaxHealth() * .75) {
                    ArenaServer.heal(player, recipient, .04 * recipient.getMaxHealth());
                    particles(room, players, recipient, ParticleTypes.HAPPY_VILLAGER);
                    effect.healed(now);
                }
            }
        }
    }

    private static void shield(ServerPlayer source, ServerPlayer target) {
        ArenaStatuses.shield(source, target, source.getMaxHealth() * .06, 60, "timed", 0, 0,
                ArenaServer.now(), "", "rune_resonance", "universal", "replace", false);
    }

    private static ServerPlayer weakest(MatchRoom room, List<ServerPlayer> players, ServerPlayer self, boolean includeSelf) {
        ServerPlayer chosen = null;
        float lowest = Float.MAX_VALUE;
        for (var candidate : players) {
            if (candidate == self && !includeSelf || !alive(candidate) || candidate.level() != room.level()
                    || room.side(candidate) != room.side(self)
                    || !ArenaGeometry.centerInRange(self, candidate, 8, false)) continue;
            float fraction = candidate.getHealth() / candidate.getMaxHealth();
            if (fraction < lowest) {
                lowest = fraction;
                chosen = candidate;
            }
        }
        return chosen;
    }

    private static void particles(MatchRoom room, List<ServerPlayer> players, ServerPlayer target, SimpleParticleType type) {
        var center = target.getBoundingBox().getCenter();
        for (var viewer : players) {
            if (MatchBot.isBot(viewer) || viewer.level() != room.level() || viewer.distanceToSqr(center) > 32 * 32
                    || viewer != target && !CombatVision.entity(viewer, target)) continue;
            room.level().sendParticles(viewer, type, false, false, center.x, center.y, center.z, 7, .28, .35, .28, .035);
        }
    }
}
