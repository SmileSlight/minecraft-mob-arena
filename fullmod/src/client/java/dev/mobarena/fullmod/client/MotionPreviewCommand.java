package dev.mobarena.fullmod.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.mobarena.fullmod.client.rig.ActorAnimatorStore;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

/** Local practice-court playback. Never dispatch a combat cue or change a player's gear or form. */
final class MotionPreviewCommand {
    private static Playback playing;

    record Playback(int actor, String style, MotionLibrary.Clip clip, double startedMs) {
        MotionLocomotion.Sample at(double nowMs) {
            double progress = (nowMs - startedMs) * clip.fps() / (1000. * (clip.frames() - 1));
            // Even a looping source plays only once in the command preview.
            return progress >= 0 && progress < 1 ? new MotionLocomotion.Sample(clip, (float)progress) : null;
        }
    }

    private MotionPreviewCommand() {}

    static void init() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) ->
                dispatcher.register(ClientCommandManager.literal("heromotion")
                        .executes(c -> run(c.getSource(), ""))
                        .then(ClientCommandManager.argument("clip", StringArgumentType.word())
                                .suggests((c, builder) -> {
                                    var rig = MotionLibrary.get(currentStyle());
                                    if (rig == null) return builder.buildFuture();
                                    return SharedSuggestionProvider.suggest(
                                            Stream.concat(rig.clips().keySet().stream(), Stream.of("stop")), builder);
                                })
                                .executes(c -> run(c.getSource(), StringArgumentType.getString(c, "clip"))))));
        // The player's body may be off-screen in first person. Cancel on the same inputs there.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            Playback p = playing;
            if (p != null && (!p.style.equals(currentStyle()) || interrupted(p.actor)
                    || p.at(ActorAnimatorStore.nowMs(p.actor)) == null)) clear();
        });
    }

    private static String currentStyle() {
        var player = Minecraft.getInstance().player;
        if (player == null || !player.isAlive() || player.isSpectator() || MatchClient.playing()
                || MobaCamera.observing() || !SkeletonClient.active() || !SkeletonGuide.inCourt()) return null;
        String hero = HeroAppearance.all().get(player.getId());
        if (hero == null || !hero.equals(SkeletonClient.hero())) return null;
        return hero.equals("ender_dragon") && !ClientHover.active(player.getId()) ? "ender_dragon_grounded" : hero;
    }

    private static boolean interrupted(int actor) {
        var player = Minecraft.getInstance().player;
        if (player == null || player.getId() != actor) return true;
        var keys = player.input.keyPresses;
        return keys.forward() || keys.backward() || keys.left() || keys.right()
                || player.getDeltaMovement().horizontalDistanceSqr() > .0001
                || SkeletonClient.skillInputHeld() || PlayerActions.actionView(actor) != null;
    }

    private static int run(FabricClientCommandSource source, String id) {
        if (id.equals("stop")) {
            clear();
            source.sendFeedback(Component.literal("已退出动作预览。"));
            return 1;
        }
        String style = currentStyle();
        var rig = MotionLibrary.get(style);
        if (rig == null) {
            source.sendError(Component.literal("请先在王城演武场选择英雄。"));
            return 0;
        }
        if (id.isEmpty()) {
            String name = ClientRoster.name(SkeletonClient.hero());
            if (style.startsWith("ender_dragon")) name += style.endsWith("_grounded") ? " · 栖落" : " · 翱翔";
            var text = Component.literal(name + "  ·  " + rig.clips().size() + " 段动作\n").withColor(0xffda91);
            for (String clip : rig.clips().keySet()) {
                text.append(Component.literal(clip + "  ").withStyle(s -> s.withColor(0x88e0ed)
                        .withClickEvent(new ClickEvent.SuggestCommand("/heromotion " + clip))));
            }
            source.sendFeedback(text.append(Component.literal("\n点击动作名补全指令，回车仅自己可见。移动、施法或 /heromotion stop 可停止。")
                    .withColor(0xb4c9d1)));
            return 1;
        }
        var clip = rig.clips().get(id);
        if (clip == null) {
            source.sendError(Component.literal("当前形态没有这个动作。输入 /heromotion 查看列表。"));
            return 0;
        }
        int actor = source.getPlayer().getId();
        if (interrupted(actor)) {
            source.sendError(Component.literal("请停下脚步，等当前攻防动作结束后再预览。"));
            return 0;
        }
        playing = new Playback(actor, style, clip, ActorAnimatorStore.nowMs(actor));
        source.sendFeedback(Component.literal("本地预览  ·  " + id).withColor(0x88e0ed));
        return 1;
    }

    static MotionLocomotion.Sample sample(int actor, String style, MotionLibrary.Rig rig, double nowMs, float speed) {
        Playback p = playing;
        if (p == null || actor != p.actor) return null;
        if (speed > .05F || !p.style.equals(style) || !p.style.equals(currentStyle())
                || rig.clips().get(p.clip.id()) != p.clip || interrupted(actor)) {
            clear();
            return null;
        }
        var sample = p.at(nowMs);
        if (sample == null) clear();
        return sample;
    }

    static void clear() { playing = null; }
}
