package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.match.MatchPackets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import org.slf4j.LoggerFactory;

/** All mutations are serialized on the Minecraft server thread. IDs are never reused within a session. */
public final class MatchRooms {
    private static final Set<MatchRoom> PAUSED = new HashSet<>();
    private static final Set<MatchRoom> SHIFTED = new HashSet<>();
    private static final Map<Integer, MatchRoom> ROOMS = new LinkedHashMap<>();
    private static final Set<UUID> BROWSING = new HashSet<>();
    private static final Map<UUID, Integer> RATE = new HashMap<>();
    private static final int MAX_ROOMS = 8;
    private static final Map<MapChoice, Integer> FIRST_SLOT = new EnumMap<>(MapChoice.class);
    private static int nextId, clock, carry;
    private static boolean stopping;
    private MatchRooms() {}

    /** Reuse the original row for migration. Separate world rows keep the two builds independent.
     * A live slot is still globally unique because it owns the team's names and bot UUIDs. */
    enum MapChoice {
        RIFT("rift", "裂晶峡谷", 8192),
        ABYSS("abyss", "春日深渊", 8704);

        final String key, title;
        final int centerZ;
        MapChoice(String key, String title, int centerZ) {
            this.key = key;
            this.title = title;
            this.centerZ = centerZ;
        }
        static MapChoice resolve(String key) {
            if (key.isEmpty()) return RIFT; // Existing room tickets and /moba create.
            for (var choice : values()) if (choice.key.equals(key)) return choice;
            return null;
        }
        MatchMap layout(int slot) {
            return new MatchMap(8192 + slot * 512, 276, centerZ, key);
        }
    }

    static void register() {
        MatchParticipant.register();
        MatchRunes.register();
        MatchTerrain.register();
        MatchVision.install();
        MatchUnits.register();
        MatchEconomy.install();
        ServerPlayNetworking.registerGlobalReceiver(MatchPackets.Action.TYPE, (request, context) -> {
            ServerPlayer p = context.player();
            if (p.hasDisconnected() || p.level().getServer().getPlayerList().getPlayer(p.getUUID()) != p) return;
            if (RATE.merge(p.getUUID(), 1, Integer::sum) > 32) return;
            MatchRoom room = room(p);
            if (room != null && !request.name().equals("open")
                    && (request.room() != room.id() || request.round() != room.round())) {
                send(p, room.view(p, ""));
                return;
            }
            handle(p, request.name(), request.value());
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!ticket(player.getItemInHand(hand))) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p) handle(p, "open", "");
            return InteractionResult.SUCCESS;
        });
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, damage) -> {
            if (!(entity instanceof ServerPlayer p)) return true;
            MatchRoom room = room(p);
            return room == null || !room.down(p, source);
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> dispatcher.register(
                Commands.literal("moba")
                        .executes(c -> command(c.getSource().getPlayerOrException(), "open", ""))
                        .then(Commands.literal("item").executes(c -> {
                            giveTicket(c.getSource().getPlayerOrException());
                            return 1;
                        }))
                        .then(Commands.literal("list").executes(c -> list(c.getSource())))
                        .then(Commands.literal("bots").requires(s -> s.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                                .then(Commands.argument("id", IntegerArgumentType.integer(1))
                                        .then(Commands.argument("mode", StringArgumentType.word())
                                                .suggests((c, b) -> {
                                                    for (String key : List.of("off", "easy", "normal", "hard")) b.suggest(key);
                                                    return b.buildFuture();
                                                }).executes(c -> configureBots(c.getSource(), IntegerArgumentType.getInteger(c, "id"),
                                                        StringArgumentType.getString(c, "mode"))))))
                        .then(Commands.literal("create").requires(s -> s.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                                .executes(c -> createCommand(c.getSource(), MapChoice.RIFT))
                                .then(Commands.literal("rift").executes(c -> createCommand(c.getSource(), MapChoice.RIFT)))
                                .then(Commands.literal("abyss").executes(c -> createCommand(c.getSource(), MapChoice.ABYSS))))
                        .then(Commands.literal("join").then(Commands.argument("id", IntegerArgumentType.integer(1))
                                .executes(c -> command(c.getSource().getPlayerOrException(), "join",
                                        Integer.toString(IntegerArgumentType.getInteger(c, "id"))))))
                        .then(Commands.literal("start").requires(s -> s.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                                .executes(c -> command(c.getSource().getPlayerOrException(), "start", ""))
                                .then(Commands.argument("id", IntegerArgumentType.integer(1)).executes(c -> {
                                    var room = ROOMS.get(IntegerArgumentType.getInteger(c, "id"));
                                    String message = room == null ? "该房间不存在" : room.startDraft();
                                    if (!message.isEmpty()) {
                                        c.getSource().sendFailure(Component.literal(message));
                                        return 0;
                                    }
                                    c.getSource().sendSuccess(() -> Component.literal("已开始禁选  #" + room.id()), false);
                                    return 1;
                                })))
                        .then(Commands.literal("leave").executes(c -> command(c.getSource().getPlayerOrException(), "leave", "")))
                        .then(pauseCommand("pause"))
                        .then(pauseCommand("resume"))
                        .then(Commands.literal("surrender")
                                .executes(c -> command(c.getSource().getPlayerOrException(), "surrender", "yes"))
                                .then(Commands.literal("yes").executes(c -> command(c.getSource().getPlayerOrException(), "surrender", "yes")))
                                .then(Commands.literal("no").executes(c -> command(c.getSource().getPlayerOrException(), "surrender", "no"))))
                        .then(Commands.literal("close").requires(s -> s.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                                .then(Commands.argument("id", IntegerArgumentType.integer(1)).executes(c -> {
                                    var room = ROOMS.get(IntegerArgumentType.getInteger(c, "id"));
                                    if (room == null) return 0;
                                    if (room.humans().isEmpty()) room.close();
                                    else room.finish(-1);
                                    c.getSource().sendSuccess(() -> Component.literal("已结束房间  #" + room.id()), false);
                                    return 1;
                                })))));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> pauseCommand(String action) {
        return Commands.literal(action)
                .executes(c -> command(c.getSource().getPlayerOrException(), action, "yes"))
                .then(Commands.literal("yes").executes(c -> command(c.getSource().getPlayerOrException(), action, "yes")))
                .then(Commands.literal("no").executes(c -> command(c.getSource().getPlayerOrException(), action, "no")));
    }

    private static int command(ServerPlayer p, String action, String value) {
        handle(p, action, value);
        return 1;
    }

    private static int configureBots(CommandSourceStack source, int id, String mode) {
        MatchRoom room = ROOMS.get(id);
        if (room == null) {
            source.sendFailure(Component.literal("该房间不存在"));
            return 0;
        }
        String error = mode.equals("off") ? room.configure("bots", "off") : room.configure("difficulty", mode);
        if (error.isEmpty() && !mode.equals("off")) error = room.configure("bots", "on");
        if (!error.isEmpty()) {
            source.sendFailure(Component.literal(error));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(room.summary()), false);
        return 1;
    }

    static ServerPlayer actor(MinecraftServer server, UUID id) {
        var real = server.getPlayerList().getPlayer(id);
        if (real != null) return real;
        for (var room : ROOMS.values()) {
            var bot = room.bot(id);
            if (bot != null && !bot.isRemoved()) return bot;
        }
        return HubServer.trainingBot(id);
    }

    private static int list(CommandSourceStack source) {
        int count = 0;
        for (var room : ROOMS.values()) if (!room.closed()) {
            source.sendSuccess(() -> Component.literal(room.summary()), false);
            count++;
        }
        if (count == 0) source.sendSuccess(() -> Component.literal("暂无对战房间"), false);
        return count;
    }

    private static int createCommand(CommandSourceStack source, MapChoice choice) {
        return source.getEntity() instanceof ServerPlayer p ? command(p, "create", choice.key)
                : create(source.getServer(), null, source, choice);
    }

    private static int create(MinecraftServer server, ServerPlayer host, CommandSourceStack source, MapChoice choice) {
        int slot = -1;
        int firstSlot = FIRST_SLOT.getOrDefault(choice, 0);
        var used = new HashSet<Integer>();
        for (var other : ROOMS.values()) if (!other.closed()) used.add(other.slot);
        for (int offset = 0; offset < MAX_ROOMS; offset++) {
            int candidate = (firstSlot + offset) % MAX_ROOMS;
            if (!used.contains(candidate)) { slot = candidate; break; }
        }
        String error = server.overworld().getDifficulty() == Difficulty.PEACEFUL
                ? "对战单位需要敌对生物，请先将难度调至简单或以上" : slot < 0 ? "当前房间已满，请先关闭闲置房间" : "";
        if (!error.isEmpty()) {
            if (host != null) browse(host, error);
            else source.sendFailure(Component.literal(error));
            return 0;
        }
        int id = ++nextId;
        var match = new MatchRoom(id, slot, choice, server.overworld());
        ROOMS.put(id, match);
        if (host != null) join(host, match);
        else source.sendSuccess(() -> Component.literal("已创建房间  #" + id + "  " + choice.title + "，使用 /moba list 查看地图进度"), false);
        return id;
    }

    private static boolean ticket(ItemStack item) {
        return HeroKit.id("match_ticket").equals(item.get(DataComponents.ITEM_MODEL));
    }

    private static void giveTicket(ServerPlayer p) {
        if (MatchParticipant.saved(p) || HubProfile.saved(p) || p.getInventory().contains(MatchRooms::ticket)) return;
        if (p.getInventory().getFreeSlot() < 0) {
            p.sendSystemMessage(Component.literal("背包已满，输入 /moba 即可查看房间"));
            return;
        }
        ItemStack item = HeroKit.item("match_ticket", "5 对 5 · 对战罗盘");
        item.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("5 对 5   ·   裂晶峡谷 / 春日深渊").withStyle(ChatFormatting.GOLD),
                Component.literal("右键浏览房间，准备后禁用并选择英雄").withStyle(ChatFormatting.AQUA),
                Component.literal("也可使用 /moba 打开房间列表").withStyle(ChatFormatting.GRAY))));
        p.getInventory().add(item);
    }

    static boolean ownsTeam(net.minecraft.world.scores.PlayerTeam team) {
        for (var room : ROOMS.values())
            if (!room.closed() && (room.team(0) == team || room.team(1) == team)) return true;
        return false;
    }

    static MatchRoom room(ServerPlayer p) {
        if (p == null) return null;
        for (var room : ROOMS.values()) if (!room.closed() && room.contains(p.getUUID())) return room;
        return null;
    }

    static void start(MinecraftServer server) {
        stopping = false;
        HubServer.start(server);
        clock = 0;
        carry = 0;
        FIRST_SLOT.clear();
    }

    static boolean joined(ServerPlayer p) {
        sweepVacant();
        MatchRoom room = room(p);
        if (room != null && room.reconnect(p)) return true;
        boolean restored = MatchParticipant.saved(p);
        if (restored) MatchParticipant.restore(p);
        return HubServer.joined(p) || restored;
    }

    static void welcome(ServerPlayer p) {
        if (!HubProfile.saved(p) && !ArenaServer.active(p) && !MatchParticipant.saved(p)
                && ServerPlayNetworking.canSend(p, MatchPackets.View.TYPE)) giveTicket(p);
    }

    static void disconnected(ServerPlayer player) {
        var current = player.level().getServer().getPlayerList().getPlayer(player.getUUID());
        if (current != null && current != player) return;
        BROWSING.remove(player.getUUID());
        RATE.remove(player.getUUID());
        var room = room(player);
        if (room != null) room.leave(player, true);
        HubServer.disconnect(player);
    }

    private static void handle(ServerPlayer p, String action, String value) {
        if (stopping) return;
        if (!ServerPlayNetworking.canSend(p, MatchPackets.View.TYPE)) {
            p.sendSystemMessage(Component.literal("请更新 MobArena 双端模组至 0.11.0 或以上以使用对战房间"));
            return;
        }
        if (HubServer.handle(p, action, value)) return;
        var current = room(p);
        if (current != null) {
            if (action.equals("leave")) {
                if (current.active() && !current.soloExit()) {
                    p.sendSystemMessage(Component.literal("多人对局请从小地图旁的投降按钮发起表决，或输入 /moba surrender"));
                    return;
                }
                current.leave(p, false);
                browse(p, "");
            } else {
                String result = current.act(p, action, value);
                if (!current.closed() && current.contains(p.getUUID()))
                    sendView(p, current, result, action.equals("open"));
            }
            return;
        }
        switch (action) {
            case "open", "refresh" -> browse(p, "");
            case "close" -> {
                BROWSING.remove(p.getUUID());
                var view = new JsonObject();
                view.addProperty("phase", "closed");
                send(p, view);
            }
            case "create" -> {
                if (!HeroKit.op(p)) { browse(p, "只有管理员可以创建房间"); return; }
                if (HubSocial.party(p).getFirst() != p) { browse(p, "请由队长创建房间"); return; }
                if (!p.isAlive() || p.isSpectator() || MatchParticipant.saved(p)) {
                    browse(p, "请先回到可操作的角色");
                    return;
                }
                var choice = MapChoice.resolve(value);
                if (choice == null) { browse(p, "未知地图，请重新选择战场"); return; }
                create(p.level().getServer(), p, null, choice);
            }
            case "join" -> {
                try { join(p, ROOMS.get(Integer.parseInt(value))); }
                catch (NumberFormatException e) { browse(p, "房间编号无效"); }
            }
        }
    }

    private static void join(ServerPlayer p, MatchRoom room) {
        if (room == null || room.closed()) { browse(p, "该房间已关闭"); return; }
        var party = HubSocial.party(p);
        if (party.isEmpty() || party.getFirst() != p) { browse(p, "请由队长带队加入"); return; }
        String error = room.join(party);
        if (!error.isEmpty()) { browse(p, error); return; }
        for (var member : party) {
            HubServer.joiningRoom(member);
            unbrowse(member);
            sendView(member, room, "", true);
        }
    }

    static void unbrowse(ServerPlayer p) { BROWSING.remove(p.getUUID()); }

    static void sendView(ServerPlayer p, MatchRoom room, String message, boolean open) {
        var view = room.view(p, message);
        if (open) view.addProperty("open", true);
        send(p, view);
    }

    static void browse(ServerPlayer p, String message) {
        if (stopping || p.hasDisconnected()) return;
        HubServer.unwatch(p);
        BROWSING.add(p.getUUID());
        JsonObject view = browser(p, message);
        view.addProperty("open", true);
        send(p, view);
    }

    private static JsonObject browser(ServerPlayer p, String message) {
        var view = new JsonObject();
        view.addProperty("op", HeroKit.op(p));
        view.addProperty("self", p.getUUID().toString());
        view.addProperty("message", message);
        view.addProperty("phase", "browser");
        var party = HubSocial.party(p);
        view.addProperty("partySize", party.size());
        view.addProperty("partyLeader", !party.isEmpty() && party.getFirst() == p);
        var rooms = new JsonArray();
        for (var room : ROOMS.values()) if (!room.closed()) rooms.add(room.listing());
        view.add("rooms", rooms);
        return view;
    }

    static void send(ServerPlayer p, JsonObject view) {
        if (!stopping && !p.hasDisconnected() && ServerPlayNetworking.canSend(p, MatchPackets.View.TYPE))
            ServerPlayNetworking.send(p, new MatchPackets.View(view.toString()));
    }

    static void tick(MinecraftServer server) {
        carry += 20;
        if (carry < EngineClock.targetTps()) return;
        carry -= EngineClock.targetTps();
        clock++;
        HubServer.tick(server, clock);
        if (clock % 20 == 0) RATE.clear();
        for (var room : List.copyOf(ROOMS.values())) {
            try {
                room.tick(clock);
            } catch (RuntimeException failure) {
                LoggerFactory.getLogger("MobArena/Match").error("Closing failed match {}", room.id(), failure);
                room.close();
            }
            if (room.closed()) {
                if (room.mapFailed()) FIRST_SLOT.put(room.choice, (room.slot + 1) % MAX_ROOMS);
                ROOMS.remove(room.id());
            }
        }
        if (clock % 20 == 0) {
            for (UUID id : Set.copyOf(BROWSING)) {
                var player = server.getPlayerList().getPlayer(id);
                if (player == null) BROWSING.remove(id);
                else send(player, browser(player, ""));
            }
        }
    }

    static void stop() {
        stopping = true;
        try {
            for (var room : List.copyOf(ROOMS.values())) {
                try {
                    room.close();
                } catch (RuntimeException failure) {
                    LoggerFactory.getLogger("MobArena/Match").error("Failed to release match {}", room.id(), failure);
                }
            }
            HubServer.stop();
        } finally {
            ROOMS.clear();
            PAUSED.clear();
            SHIFTED.clear();
            BROWSING.clear();
            RATE.clear();
        }
    }

    static void cancelRecall(ServerPlayer p) {
        MatchRoom current = room(p);
        if (current != null && current.active()) current.cancelRecall(p);
    }

    // The dedicated server stops normal Fabric ticks while sleeping. Never advance gameplay here.
    public static void sweepVacant() {
        if (stopping || ROOMS.isEmpty()) return;
        long now = System.nanoTime();
        for (var room : List.copyOf(ROOMS.values())) {
            if (room.expiredWhileEmpty(now)) room.closeVacant();
            if (room.closed()) ROOMS.remove(room.id());
        }
    }

    static void clockChanged(MatchRoom room) {
        if (room.paused()) PAUSED.add(room);
        else PAUSED.remove(room);
        if (room.active()) SHIFTED.add(room);
        else SHIFTED.remove(room);
    }

    public static boolean paused(Entity subject) {
        if (PAUSED.isEmpty() || subject == null || subject.level().isClientSide()) return false;
        if (subject instanceof LivingEntity living) {
            var room = arena(living);
            return room != null && room.paused();
        }
        for (var room : PAUSED)
            if (room.level() == subject.level() && subject.getY() >= room.map().groundY() - 5
                    && room.map().inside(subject.position())) return true;
        return false;
    }

    static long localTime(Entity subject, long raw) {
        if (SHIFTED.isEmpty() || subject == null || subject.level().isClientSide()) return raw;
        if (subject instanceof LivingEntity living) {
            var room = arena(living);
            return room == null ? raw : room.localTime(raw);
        }
        for (var room : SHIFTED)
            if (room.level() == subject.level() && subject.getY() >= room.map().groundY() - 5
                    && room.map().inside(subject.position())) return room.localTime(raw);
        return raw;
    }

    static MatchRoom arena(LivingEntity entity) {
        if (entity instanceof ServerPlayer p) {
            MatchRoom room = room(p);
            return room != null && room.active() ? room : null;
        }
        if (entity == null || ROOMS.isEmpty()) return null;
        var owner = ArenaSummons.owner(entity);
        if (owner != null) return arena(owner);
        for (var room : ROOMS.values())
            if (room.active() && room.level() == entity.level() && room.map().inside(entity.position())
                    && entity.getY() >= room.map().groundY() - 5) return room;
        return null;
    }

    static boolean allowDamage(LivingEntity target, DamageSource source) {
        if (!HubServer.allowDamage(target, source)) return false;
        if (ROOMS.isEmpty()) return !MatchUnits.building(target);
        var room = arena(target);
        if (room != null && room.paused()) return false;
        if (room == null && MatchUnits.building(target)) return false;
        // A ballot or a disconnect can end combat before next tick restores the participants.
        if (target instanceof ServerPlayer p && MatchParticipant.saved(p)
                && (room == null || MatchParticipant.waiting(p))) return false;
        if (source.getEntity() instanceof LivingEntity attacker) {
            if (room == null && attacker instanceof ServerPlayer p && MatchParticipant.saved(p)) return false;
            if (arena(attacker) != room) return false;
            if (attacker != target && room != null && attacker.isAlliedTo(target)) return false;
        }
        if (MatchVision.isWard(target)) return false;
        return room == null || room.units().allowDamage(target, source);
    }

    static void damaged(LivingEntity target, DamageSource source) {
        var room = arena(target);
        if (room == null) return;
        ServerPlayer dealer = source.getEntity() instanceof ServerPlayer p ? p
                : source.getEntity() instanceof LivingEntity mob ? ArenaSummons.owner(mob) : null;
        if (MatchUnits.tower(target)) room.units().breakPlates(target, dealer);
        room.hit(dealer, target);
    }

    static boolean death(LivingEntity target, DamageSource source) {
        MatchRoom room = arena(target);
        return room != null && room.units().death(target, source);
    }
}
