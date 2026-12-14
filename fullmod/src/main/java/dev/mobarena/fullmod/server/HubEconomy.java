package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.match.HeroRoles;
import dev.mobarena.fullmod.match.HubCatalog;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;

import static dev.mobarena.fullmod.match.HubCatalog.*;

/** Persistent player account. The round's equipment gold and temporary hero escrow never touch it. */
public final class HubEconomy {
    private static final ZoneId ZONE = ZoneId.of("Asia/Hong_Kong");
    private static final String DEFAULT = "default";
    private static final String FRAME_SLOT = "avatar";
    private static final Map<MatchRoom, Set<UUID>> SETTLED = new WeakHashMap<>();
    private static AttachmentType<Account> data;
    private static Rotation rotation;

    private HubEconomy() {}

    /** Epoch days keep first wins independent of play time and of server restarts. */
    private record Wallet(int gold, long monday, int weekly, long firstWin, long parkour, int best) {
        static final Codec<Wallet> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, Integer.MAX_VALUE).fieldOf("gold").forGetter(Wallet::gold),
                Codec.LONG.fieldOf("monday").forGetter(Wallet::monday),
                Codec.intRange(0, Integer.MAX_VALUE).fieldOf("weekly").forGetter(Wallet::weekly),
                Codec.LONG.fieldOf("first_win").forGetter(Wallet::firstWin),
                Codec.LONG.fieldOf("parkour").forGetter(Wallet::parkour),
                Codec.INT.fieldOf("best").forGetter(Wallet::best)
        ).apply(i, Wallet::new));

        int earned(long week) { return week > monday ? 0 : weekly; }
        int credit(int amount) { return Math.clamp((long) gold + amount, 0, Integer.MAX_VALUE); }
    }

    /** One immutable attachment replacement commits both a debit and the corresponding ownership. */
    private record Account(Wallet wallet, Map<String, Integer> games, Set<String> purchases, Map<String, String> equipped) {
        static final Account EMPTY = new Account(new Wallet(0, 0, 0, 0, 0, 0), Map.of(), Set.of(), Map.of());
        static final Codec<Account> CODEC = RecordCodecBuilder.create(i -> i.group(
                Wallet.CODEC.fieldOf("wallet").forGetter(Account::wallet),
                Codec.unboundedMap(Codec.STRING, Codec.intRange(0, Integer.MAX_VALUE)).fieldOf("games").forGetter(Account::games),
                Codec.STRING.listOf().<Set<String>>xmap(Set::copyOf, List::copyOf).fieldOf("purchases").forGetter(Account::purchases),
                Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("equipped").forGetter(Account::equipped)
        ).apply(i, Account::new));

        Account {
            games = Map.copyOf(games);
            purchases = Set.copyOf(purchases);
            equipped = Map.copyOf(equipped);
        }

        boolean owns(String hero) { return STARTERS.contains(hero) || purchases.contains("hero/" + hero); }
        boolean has(String slot, String item) { return DEFAULT.equals(item) || purchases.contains(slot + "/" + item); }
        String active(String slot) {
            String selected = equipped.getOrDefault(slot, DEFAULT);
            return has(slot, selected) ? selected : DEFAULT;
        }

        void equip(ServerPlayer player, String slot, String key) {
            var next = new HashMap<>(equipped);
            if (DEFAULT.equals(key)) next.remove(slot);
            else next.put(slot, key);
            player.setAttached(data, new Account(wallet, games, purchases, next));
        }

        String buy(ServerPlayer player, String key, int cost, String message) {
            if (purchases.contains(key)) return "已永久拥有";
            if (cost <= 0) return "商品不可购买";
            if (wallet.gold < cost) return "还差 " + (cost - wallet.gold) + " 金币";
            var next = new HashSet<>(purchases);
            next.add(key);
            var balance = new Wallet(wallet.gold - cost, wallet.monday, wallet.weekly, wallet.firstWin, wallet.parkour, wallet.best);
            player.setAttached(data, new Account(balance, games, next, equipped));
            return message + "  −" + cost + " 金币";
        }
    }

    static void register() {
        if (data == null) data = AttachmentRegistry.create(HeroKit.id("hub_economy"),
                b -> b.persistent(Account.CODEC).copyOnDeath());
    }

    private static Account read(ServerPlayer player) {
        return player.getAttachedOrElse(data, Account.EMPTY);
    }

    private static LocalDate monday(LocalDate day) {
        return day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    private record Rotation(ArenaCatalog.Snapshot catalog, long week, List<String> visible, Set<String> free) {}

    /** A full ten bans and nine prior picks must still leave a new player's last pick possible. */
    private static Rotation rotation(long week) {
        var catalog = ArenaCatalog.snapshot();
        if (rotation != null && rotation.catalog == catalog && rotation.week == week) return rotation;
        var visible = catalog.heroIds().stream().filter(HubEconomy::available).toList();
        var candidates = visible.stream().filter(id -> !STARTERS.contains(id)).toList();
        int permanent = visible.size() - candidates.size();
        var free = new HashSet<String>();
        for (String lane : MatchDraft.LANES) {
            var pool = candidates.stream().filter(id -> {
                var preferences = HeroRoles.lanes(id);
                return !preferences.isEmpty() && lane.equals(preferences.getFirst());
            }).toList();
            for (int i = 0; i < Math.min(3, pool.size()); i++)
                free.add(pool.get(Math.floorMod(week / 7 + i, pool.size())));
        }
        for (int i = 0; i < candidates.size() && free.size() + permanent < 20; i++)
            free.add(candidates.get(Math.floorMod(week / 7 + i, candidates.size())));
        return rotation = new Rotation(catalog, week, visible, Set.copyOf(free));
    }

    private static boolean available(String id) {
        if (id == null || id.isEmpty()) return false;
        var hero = ArenaCatalog.snapshot().hero(id);
        return hero != null && !ArenaJson.bool(hero, "hidden", false);
    }

    static boolean owned(ServerPlayer player, String hero) {
        return available(hero) && read(player).owns(hero);
    }

    static boolean unlocked(ServerPlayer player, String hero) {
        return available(hero) && (HeroKit.op(player) || read(player).owns(hero)
                || rotation(monday(LocalDate.now(ZONE)).toEpochDay()).free.contains(hero));
    }

    public static String skin(ServerPlayer player, String hero) {
        if (!available(hero)) return DEFAULT;
        String id = read(player).active("skin/" + hero);
        return SKINS.contains(id) ? id : DEFAULT;
    }

    static String frame(ServerPlayer player) {
        return HubCatalog.frame(read(player).active(FRAME_SLOT)).id();
    }

    static String action(ServerPlayer player, String action, String value) {
        if (MatchBot.isBot(player) || MatchParticipant.saved(player)) return "请在大厅使用商店";
        if (action == null || value == null || action.length() > 20 || value.length() > 96) return "操作无效";
        var account = read(player);
        return switch (action) {
            case "store_buyHero" -> {
                if (!available(value)) yield "英雄不可用";
                if (account.owns(value)) yield "已永久拥有该英雄";
                String name = ArenaJson.str(ArenaCatalog.snapshot().hero(value), "name", value);
                yield account.buy(player, "hero/" + value, heroPrice(value), "已解锁 " + name);
            }
            case "store_buySkin", "store_equipSkin" -> {
                int split = value.lastIndexOf(':');
                if (split <= 0) yield "请选择英雄和皮肤";
                String hero = value.substring(0, split), skin = value.substring(split + 1);
                if (!available(hero) || !SKINS.contains(skin)) yield "皮肤不可用";
                String slot = "skin/" + hero;
                if (action.equals("store_buySkin")) {
                    if (account.has(slot, skin)) yield "已永久拥有该皮肤";
                    if (!account.owns(hero) && !HeroKit.op(player)) yield "请先永久解锁该英雄";
                    if (skin.equals("legend") && mastery(account.games.getOrDefault(hero, 0)) < MASTERY_MAX)
                        yield "该英雄熟练度达到 5 级后可购买";
                    yield account.buy(player, slot + "/" + skin, skinPrice(skin), "已解锁 " + skinName(skin) + "皮肤");
                }
                if (!account.has(slot, skin)) yield "尚未拥有该皮肤";
                account.equip(player, slot, skin);
                yield "已穿戴 " + skinName(skin) + "皮肤";
            }
            case "store_buyFrame" -> {
                var pool = FRAMES.stream().filter(f -> !account.has(FRAME_SLOT, f.id())).toList();
                if (pool.isEmpty()) yield "头像框已全部集齐";
                // A repeated click from the previous view cannot buy another box.
                if (!Integer.toString(FRAMES.size() - pool.size()).equals(value)) yield "头像框收藏已更新，请重新确认";
                if (account.wallet.gold < BLIND_PRICE) yield "还差 " + (BLIND_PRICE - account.wallet.gold) + " 金币";
                var frame = pool.get(player.getRandom().nextInt(pool.size()));
                yield account.buy(player, FRAME_SLOT + "/" + frame.id(), BLIND_PRICE, "获得头像框「" + frame.name() + "」");
            }
            case "store_equipFrame" -> {
                var frame = HubCatalog.frame(value);
                if (!frame.id().equals(value) || !account.has(FRAME_SLOT, value)) yield "尚未拥有该头像框";
                account.equip(player, FRAME_SLOT, value);
                yield "已佩戴「" + frame.name() + "」";
            }
            default -> "未知商店操作";
        };
    }

    /** Called only by match settlement, never by the lobby packet handler. Each room hosts one game. */
    static String reward(ServerPlayer player, String hero, boolean won, boolean star) {
        var room = MatchRooms.room(player);
        if (room == null || MatchBot.isBot(player) || !MatchParticipant.saved(player) || !available(hero)) return "";
        var credited = SETTLED.computeIfAbsent(room, ignored -> new HashSet<>());
        if (credited.contains(player.getUUID())) return "";
        var account = read(player);
        var wallet = account.wallet;
        LocalDate today = LocalDate.now(ZONE);
        long week = monday(today).toEpochDay();
        int weekly = wallet.earned(week);
        int base = won ? WIN_GOLD : LOSS_GOLD;
        int amount = Math.min(Math.max(0, WEEKLY_CAP - weekly), base + (star ? STAR_GOLD : 0));
        boolean first = won && today.toEpochDay() > wallet.firstWin;
        int total = amount + (first ? FIRST_WIN_GOLD : 0);
        var next = new Wallet(wallet.credit(total), Math.max(week, wallet.monday), weekly + amount,
                first ? today.toEpochDay() : wallet.firstWin, wallet.parkour, wallet.best);
        var games = new HashMap<>(account.games);
        int played = games.compute(hero, (id, count) -> count == null ? 1 : Math.clamp(count + 1L, 0, Integer.MAX_VALUE));
        player.setAttached(data, new Account(next, games, account.purchases, account.equipped));
        credited.add(player.getUUID());
        return "金币 +" + total + " · 对局 +" + Math.min(base, amount)
                + (star ? (won ? " · MVP +" : " · SVP +") + Math.max(0, amount - base) : "")
                + (first ? " · 每日首胜 +" + FIRST_WIN_GOLD : "")
                + (next.weekly >= WEEKLY_CAP ? " · 本周对局金币已满" : "")
                + " · 熟练度 " + mastery(played) + " 级";
    }

    /** The course controller verifies checkpoints and computes the elapsed time on the server. */
    static String parkour(ServerPlayer player, int seconds) {
        if (seconds <= 0 || MatchBot.isBot(player) || MatchParticipant.saved(player)) return "";
        var account = read(player);
        var wallet = account.wallet;
        long day = LocalDate.now(ZONE).toEpochDay();
        boolean first = day > wallet.parkour;
        boolean record = wallet.best <= 0 || seconds < wallet.best;
        if (first || record) {
            var next = new Wallet(wallet.credit(first ? PARKOUR_GOLD : 0), wallet.monday, wallet.weekly,
                    wallet.firstWin, Math.max(day, wallet.parkour), record ? seconds : wallet.best);
            player.setAttached(data, new Account(next, account.games, account.purchases, account.equipped));
        }
        return "跑酷用时 " + seconds + " 秒" + (record ? " · 个人最佳" : "")
                + (first ? " · 今日首通 +" + PARKOUR_GOLD + " 金币" : " · 今日奖励已领取");
    }

    static void write(ServerPlayer player, JsonObject json) {
        var account = read(player);
        var wallet = account.wallet;
        LocalDate day = LocalDate.now(ZONE);
        LocalDate monday = monday(day);
        var pool = rotation(monday.toEpochDay());
        var out = new JsonObject();
        out.addProperty("gold", wallet.gold);
        out.addProperty("weekly", wallet.earned(pool.week));
        out.addProperty("weeklyCap", WEEKLY_CAP);
        out.addProperty("firstWin", day.toEpochDay() <= wallet.firstWin);
        out.addProperty("parkour", day.toEpochDay() <= wallet.parkour);
        out.addProperty("parkourBest", wallet.best);
        out.addProperty("resetAt", monday.plusWeeks(1).atStartOfDay(ZONE).toInstant().toEpochMilli());
        var frames = new JsonArray();
        for (var frame : FRAMES) if (account.has(FRAME_SLOT, frame.id())) frames.add(frame.id());
        out.add("frames", frames);
        out.addProperty("frame", frame(player));
        var heroes = new JsonObject();
        boolean op = HeroKit.op(player);
        for (String hero : pool.visible) {
            int played = account.games.getOrDefault(hero, 0);
            boolean owned = account.owns(hero);
            boolean free = pool.free.contains(hero);
            var row = new JsonObject();
            row.addProperty("owned", owned);
            row.addProperty("free", free);
            row.addProperty("unlocked", op || owned || free);
            row.addProperty("mastery", mastery(played));
            row.addProperty("games", played);
            row.addProperty("skin", skin(player, hero));
            var skins = new JsonArray();
            for (String skin : SKINS) if (account.has("skin/" + hero, skin)) skins.add(skin);
            row.add("skins", skins);
            heroes.add(hero, row);
        }
        out.add("heroes", heroes);
        json.add("hubEconomy", out);
    }
}
