package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.MatchPackets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

/** The original character, temporary hub inventory and match belong to separate save layers. */
final class HubServer {
    private static final Set<String> PLACES = Set.of("menu", "home", "social", "training", "shop",
            "parkour", "battle", "runes", "outside");
    private static final Map<UUID, String> pending = new HashMap<>();
    private static final Set<UUID> watching = new HashSet<>();
    private static ServerLevel world;
    private static HubTerrain court;
    private static HubTraining training;
    private static HubParkour course;
    private static HubGates gates;
    private static HubLaunchPads pads;
    private HubServer() {}

    static void register() {
        HubProfile.register();
        HubEconomy.register();
        HubSocial.register();
        HubItems.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> {
            var hub = Commands.literal("hub").executes(ctx -> {
                open(ctx.getSource().getPlayerOrException(), "home");
                return 1;
            });
            for (String place : PLACES) hub.then(Commands.literal(place).executes(ctx -> {
                open(ctx.getSource().getPlayerOrException(), place);
                return 1;
            }));
            dispatcher.register(hub);
        });
    }

    static void start(MinecraftServer server) { HubSocial.start(server); }

    static void stop() {
        pending.clear();
        watching.clear();
        HubSocial.stop();
        if (pads != null) pads.close();
        if (gates != null) gates.close();
        if (training != null) training.close();
        if (course != null) course.close();
        if (court != null) court.close();
        world = null;
        pads = null;
        gates = null;
        training = null;
        course = null;
        court = null;
    }

    static boolean inside(ServerPlayer p) {
        return HubProfile.saved(p) && !MatchParticipant.saved(p);
    }

    static boolean free(ServerPlayer p) {
        return inside(p) && !HubTraining.enrolled(p);
    }

    static boolean joined(ServerPlayer p) {
        if (!ServerPlayNetworking.canSend(p, MatchPackets.View.TYPE)) return false;
        pending.put(p.getUUID(), "home");
        return inside(p);
    }

    static void disconnect(ServerPlayer p) {
        if (pads != null) pads.cancel(p);
        pending.remove(p.getUUID());
        unwatch(p);
        if (course != null) course.leave(p);
        if (training != null) training.leave(p);
        HubSocial.disconnect(p);
    }

    static void tick(MinecraftServer server, int clock) {
        if (world == null) {
            world = server.overworld();
            court = new HubTerrain(world);
            training = new HubTraining(world);
            course = new HubParkour(world);
        }
        court.tick();
        training.tick();
        course.tick();
        if (court.ready()) {
            if (gates == null) gates = new HubGates(world);
            gates.tick();
            if (pads == null) pads = new HubLaunchPads(world);
            pads.tick(course);
        }
        if (clock % 5 != 0) return;
        for (var p : server.getPlayerList().getPlayers()) {
            if (!p.isAlive() || p.hasDisconnected() || MatchParticipant.saved(p)) continue;
            String request = pending.get(p.getUUID());
            if (request != null) {
                if (court.ready() || !court.error().isEmpty()) {
                    pending.remove(p.getUUID());
                    if (MatchRooms.room(p) == null) open(p, request);
                } else if (clock % 20 == 0) p.displayClientMessage(Component.literal(
                        "水晶王城正在准备  " + court.progress() + "%").withColor(0x89DBFC), true);
                continue;
            }
            if (!inside(p) || !court.ready()) continue;
            if (training.playing(p)) {
                if (training.ready() && (p.level() != world || !HubTraining.inside(p.position())
                        || HubLanding.stuck(p, HubTraining.spawn()))) {
                    Vec3 point = HubLanding.resolve(world, p, HubTraining.spawn(), null);
                    if (point != null) {
                        ServerMotion.cancel(p);
                        MatchParticipant.move(p, world, point, 180, 0);
                    }
                }
                continue;
            }
            if (!course.playing(p) && (p.level() != world || !HubTerrain.inside(p.position())
                    || HubLanding.stuck(p, HubTerrain.spawn())))
                returnHome(p);
            p.resetFallDistance();
            p.getFoodData().setFoodLevel(20);
            if (clock % 20 == 0) HubItems.ensure(p);
        }
    }

    static void joiningRoom(ServerPlayer p) {
        if (pads != null) pads.cancel(p);
        pending.remove(p.getUUID());
        unwatch(p);
        if (HubTraining.enrolled(p)) returnHome(p);
    }

    static void drafting(ServerPlayer p) {
        joiningRoom(p);
        if (inside(p) && course.playing(p)) returnHome(p);
    }

    static Vec3 matchReturnPoint(ServerPlayer p, ServerLevel destination, Vec3 previous) {
        if (destination != world || court == null || !court.ready()) {
            pending.put(p.getUUID(), "home");
            return null;
        }
        return HubLanding.resolve(world, p, HubTerrain.spawn(), previous);
    }

    private static boolean returnHome(ServerPlayer p) {
        if (court == null || !court.ready()) return false;
        Vec3 point = HubLanding.resolve(world, p, HubTerrain.spawn(), null);
        if (point == null) {
            p.displayClientMessage(Component.literal("王城落点被挡住了，请稍后重试或使用 /hub outside"), true);
            return false;
        }
        if (pads != null) pads.cancel(p);
        course.leave(p);
        training.leave(p);
        if (!HubProfile.enter(p, world, point)) return false;
        HubItems.ensure(p);
        HeroKit.selectWeapon(p, 0);
        return true;
    }

    private static void note(ServerPlayer p, String message) {
        p.sendSystemMessage(Component.literal(message).withColor(0xEEC97A));
    }

    static void open(ServerPlayer p, String destination) {
        if (!PLACES.contains(destination) || p.hasDisconnected() || !p.isAlive() || MatchBot.isBot(p)) return;
        var room = MatchRooms.room(p);
        if (MatchParticipant.saved(p) || room != null && !room.preparing()) return;
        if (room != null && (destination.equals("training") || destination.equals("outside"))) {
            note(p, "请先离开准备房间");
            return;
        }
        if (pads != null && (destination.equals("home") || destination.equals("parkour")
                || destination.equals("training") || destination.equals("outside"))) pads.cancel(p);
        pending.remove(p.getUUID());
        unwatch(p);
        MatchRooms.unbrowse(p);
        if (destination.equals("outside")) {
            if (course != null) course.leave(p);
            if (training != null) training.leave(p);
            HubSocial.leaveHub(p);
            HubProfile.restore(p);
            dismiss(p);
            return;
        }
        if (destination.equals("battle")) {
            if (HubTraining.enrolled(p) && !returnHome(p)) return;
            if (room != null) MatchRooms.sendView(p, room, "", true);
            else MatchRooms.browse(p, "");
            return;
        }
        if (court == null || !court.ready()) {
            if (court != null && !court.error().isEmpty()) {
                note(p, court.error() + "。可使用 /hub outside 返回原练习场");
                return;
            }
            pending.put(p.getUUID(), destination);
            return;
        }
        if ((!inside(p) || destination.equals("home")) && !returnHome(p)) return;
        if (!inside(p)) return;
        switch (destination) {
            case "home" -> {
                dismiss(p);
                p.displayClientMessage(Component.literal("水晶王城  ·  Shift + 右键星缘徽章打开主菜单   /hub outside 返回原练习场")
                        .withColor(0x8EE8FF), true);
            }
            case "shop", "social", "menu", "runes" -> page(p, destination.equals("menu") ? "home" : destination, "");
            case "training" -> {
                if (!training.ready()) {
                    page(p, "home", training.error().isEmpty() ? "训练场正在准备 " + training.progress() + "%" : training.error());
                    return;
                }
                boolean entering = !training.playing(p);
                Vec3 point = entering ? HubLanding.resolve(world, p, HubTraining.spawn(), null) : null;
                if (entering && point == null) {
                    page(p, "home", "训练场落点被挡住了，请稍后重试");
                    return;
                }
                if (course.playing(p) && !returnHome(p)) return;
                training.enter(p);
                if (entering && training.playing(p)) MatchParticipant.move(p, world, point, 180, 0);
            }
            case "parkour" -> {
                if (!course.ready()) {
                    page(p, "home", course.error().isEmpty() ? "跑酷赛道正在准备，请稍后再试" : course.error());
                    return;
                }
                if (training.playing(p) && !returnHome(p)) return;
                dismiss(p);
                course.enter(p);
            }
        }
    }

    static void parkourFinish(ServerPlayer p, int seconds) {
        if (!free(p)) return;
        String message = HubEconomy.parkour(p, seconds);
        returnHome(p);
        note(p, message);
    }

    static boolean handle(ServerPlayer p, String action, String value) {
        if (action.equals("hub")) { open(p, value); return true; }
        if (action.equals("unwatch")) { unwatch(p); return true; }
        if (!inside(p)) return false;
        var room = MatchRooms.room(p);
        if (room != null && !room.preparing()) return false;
        if (action.equals("train")) { choose(p, value); return true; }
        if (action.equals("train_tp")) {
            if (training != null) training.teleport(p, value);
            return true;
        }
        if (action.equals("train_minions")) {
            if (training != null) training.spawnMinions(p, value);
            return true;
        }
        if (action.equals("train_bot")) {
            if (training != null) training.spawnTrainingBot(p, value);
            return true;
        }
        if (action.equals("hub_rune_save") || action.equals("hub_rune_default")) {
            if (!p.isAlive() || MatchBot.isBot(p)) return true;
            var edit = MatchRunes.editTemplates(p, action.substring("hub_".length()), value);
            page(p, "runes", edit.notice());
            return true;
        }
        if (action.startsWith("social_")) {
            String message = HubSocial.action(p, action, value);
            if (watching.contains(p.getUUID())) page(p, "social", message);
            else note(p, message);
            return true;
        }
        if (action.startsWith("store_")) {
            String message = HubEconomy.action(p, action, value);
            page(p, "shop", message);
            ArenaServer.sendAppearance(p, p);
            for (var viewer : net.fabricmc.fabric.api.networking.v1.PlayerLookup.tracking(p))
                ArenaServer.sendAppearance(viewer, p);
            return true;
        }
        return false;
    }

    static void choose(ServerPlayer p, String hero) {
        if (training == null || !training.playing(p) || MatchRooms.room(p) != null) return;
        if (training.choose(p, hero)) dismiss(p);
        else page(p, "training", "暂时无法选择该英雄，请确认已进入训练场");
    }

    static void addFriend(ServerPlayer p, ServerPlayer other) {
        if (free(p) && free(other)) handle(p, "social_add", other.getUUID().toString());
    }

    static void unwatch(ServerPlayer p) { watching.remove(p.getUUID()); }

    static void refreshSocial(ServerPlayer p) {
        if (watching.contains(p.getUUID()) && inside(p)) emit(p, "social", "", true);
    }

    static void page(ServerPlayer p, String key, String message) {
        MatchRooms.unbrowse(p);
        if (key.equals("social")) watching.add(p.getUUID());
        else unwatch(p);
        emit(p, key, message, false);
    }

    private static void emit(ServerPlayer p, String key, String message, boolean refresh) {
        var data = new JsonObject();
        data.addProperty("phase", "hub");
        data.addProperty("page", key);
        data.addProperty("refresh", refresh);
        data.addProperty("message", message);
        data.addProperty("op", HeroKit.op(p));
        if (key.equals("social")) HubSocial.write(p, data);
        else if (key.equals("runes")) MatchRunes.writeLobby(p, data);
        else HubEconomy.write(p, data);
        MatchRooms.send(p, data);
    }

    private static void dismiss(ServerPlayer p) {
        unwatch(p);
        var data = new JsonObject();
        data.addProperty("phase", "hub_close");
        MatchRooms.send(p, data);
    }

    static void appearance(ServerPlayer viewer, ServerPlayer owner) {
        var data = new JsonObject();
        data.addProperty("phase", "skin");
        data.addProperty("entityId", owner.getId());
        data.addProperty("skin", MatchBot.isBot(owner) || !ArenaServer.active(owner)
                ? "default" : HubEconomy.skin(owner, ArenaServer.heroId(owner)));
        data.addProperty("frame", MatchBot.isBot(owner) ? "default" : HubEconomy.frame(owner));
        MatchRooms.send(viewer, data);
    }

    static boolean allowDamage(LivingEntity target, DamageSource source) {
        if (target instanceof ServerPlayer p && free(p)) return false;
        return training == null || training.allowDamage(target, source);
    }

    static void damage(LivingEntity target, DamageSource source, float amount) {
        if (training != null) training.damage(target, source, amount);
    }

    static ServerPlayer trainingBot(UUID id) {
        return training == null ? null : training.bot(id);
    }
}
