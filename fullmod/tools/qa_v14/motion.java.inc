package dev.mobarena.fullmod.client;

import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;

/** Probe the local avatar after the game has applied the new pose to a rig.
 * Compiled into the temporary client only. Never calls animation selection.
 */
final class MotionTrace {
    static String label = "-";

    static void observe(int actor, String style, String action, Function<String, ModelPart> parts) {
        var player = Minecraft.getInstance().player;
        if (player == null || actor != player.getId() || label.equals("-")) return;
        MotionLibrary.Rig rig = MotionLibrary.get(style);
        var clip = rig == null ? null : rig.clips().get(action);
        if (clip == null) {
            System.out.println("QA_MOTION_MISSING case="+label+" style="+style+" clip="+action);
            return;
        }
        int visible = 0;
        double motion = 0;
        for (var b : rig.bones()) {
            if (b.parent() == null || b.name().startsWith("fx_")) continue;
            var part = parts.apply(b.name());
            if (part == null || !part.visible || part.skipDraw) continue;
            visible++;
            motion += Math.abs(part.xRot) + Math.abs(part.yRot) + Math.abs(part.zRot)
                    + .0625 * (Math.abs(part.x) + Math.abs(part.y) + Math.abs(part.z))
                    + Math.abs(part.xScale) + Math.abs(part.yScale) + Math.abs(part.zScale);
        }
        if (!Double.isFinite(motion)) throw new IllegalStateException("Non-finite pose "+style+"/"+action);
        var view = PlayerActions.actionView(actor);
        String source = view == null ? "-" : view.skill().isEmpty() ? "basic" : view.skill();
        System.out.println("QA_MOTION case="+label+" style="+style+" clip="+clip.id()
                +" skill="+clip.skillId()+" source="+source+" joints="+visible+" motion="+motion);
    }
}
