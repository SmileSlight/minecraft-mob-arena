package dev.mobarena.fullmod.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;

/** Baked rigid parts. The live and remote views use a single geometry submission per actor. */
final class MatchUnitRig {
    enum Joint { LEG, HIND, ARM, WING, TAIL, HEAD, JAW, SIEGE, STRING }
    private record Part(Joint joint, int side, double x, double y, double z, MatchStructureMesh mesh) {}

    final MatchStructureMesh body;
    final double height;
    private final List<Part> parts = new ArrayList<>();
    private final String model;
    private final boolean infantry;

    MatchUnitRig(String kind, int side) {
        this.model = kind;
        infantry = side >= 0;
        body = new MatchStructureMesh();
        height = infantry ? MatchLaneArt.height(kind) : MatchCampArt.height(kind);
        if (infantry) MatchLaneArt.build(this, kind, side == 1);
        else MatchCampArt.build(this, kind);
    }

    /** Offline artwork previews bake the entire bind pose into one mesh. */
    MatchUnitRig(MatchStructureMesh flat) {
        body = flat;
        model = "";
        height = 1;
        infantry = false;
    }

    MatchStructureMesh part(Joint joint, int side, double x, double y, double z) {
        if (model.isEmpty()) return body;
        var mesh = new MatchStructureMesh();
        parts.add(new Part(joint, side, x, y, z, mesh));
        return mesh;
    }

    void still(PoseStack.Pose root, VertexConsumer out) {
        body.emit(root, out, false);
        for (var part : parts) part.mesh.emit(root, out, false);
    }

    private static float smooth(double x) {
        x = Math.clamp(x, 0, 1);
        return (float)(x * x * (3 - 2 * x));
    }

    void emit(PoseStack.Pose root, VertexConsumer out, double tick, int id, float stride, float speed,
              float phase, float hurt) {
        PoseStack pose = new PoseStack();
        pose.last().set(root);
        float walk = Math.min(1, speed * 1.65F);
        float step = (float)Math.sin(stride * 1.18) * walk;
        float breath = (float)Math.sin(tick * .18 + id);
        float prepare = smooth(phase / .36) * (1 - smooth((phase - .36) / .14));
        float hit = smooth((phase - .36) / .14) * (1 - smooth((phase - .5) / .5));
        boolean shooter = model.equals("back") || model.equals("cannon");
        boolean frog = model.equals("gromp");
        float lift = frog ? (float)Math.abs(Math.sin(stride * .71)) * walk * .23F : Math.abs(step) * .044F;
        float reach = shooter ? -.045F * hit : .09F * hit;
        pose.translate(0, height * lift, height * (reach - .044 * prepare - .036 * hurt));
        pose.scale(1, 1 + breath * .011F - .035F * prepare - .035F * hurt, 1);
        pose.mulPose(Axis.XP.rotationDegrees(3 * walk + 7 * hit - 5 * prepare - 5 * hurt));
        if (infantry) pose.mulPose(Axis.YP.rotationDegrees((shooter ? 9 : -17) * (prepare - hit)));
        body.emit(pose.last(), out, false);
        for (var part : parts) {
            int s = part.side;
            pose.pushPose();
            pose.translate(part.x, part.y, part.z);
            switch (part.joint) {
                case LEG, HIND -> {
                    float strideAngle = frog ? lift * 105 : step * s * (infantry ? 29 : 23);
                    pose.mulPose(Axis.XP.rotationDegrees(part.joint == Joint.HIND ? -strideAngle : strideAngle));
                }
                case ARM, STRING -> {
                    if (shooter) {
                        // Draw the string hand towards the cheek, keep the forward hand braced.
                        float draw = prepare + hit;
                        if (model.equals("back") && (part.joint == Joint.STRING || s > 0)) {
                            pose.translate(0, .076 * draw * height, (.115 * prepare + .036 * hit) * height);
                            if (part.joint == Joint.STRING) {
                                float pull = prepare * .65F;
                                pose.mulPose(Axis.XP.rotation(s * pull));
                                pose.scale(1, 1 / (float)Math.cos(pull), 1);
                            }
                        } else {
                            pose.translate(0, .049 * draw * height, (s < 0 ? -.10 : .08) * prepare * height);
                            pose.mulPose(Axis.XP.rotationDegrees(-draw * (s < 0 ? 46 : 12) - step * s * 7));
                        }
                    } else if (infantry && s < 0) {
                        pose.mulPose(Axis.YP.rotationDegrees(-32 * prepare + 28 * hit));
                        pose.mulPose(Axis.XP.rotationDegrees(-50 * prepare + 44 * hit - step * s * 13));
                    } else {
                        pose.mulPose(Axis.XP.rotationDegrees(-step * s * 18 - prepare * 18 - hit * (infantry ? 9 : 66)));
                    }
                }
                case WING -> {
                    float flap = (float)Math.sin(tick * .24 + id) * (6 + 12 * walk);
                    pose.mulPose(Axis.ZP.rotationDegrees(s * (flap + 19 * prepare - hit * 16)));
                }
                case HEAD -> {
                    pose.translate(0, 0, height * .09 * hit);
                    pose.mulPose(Axis.XP.rotationDegrees(-3 * breath + hit * 12 - prepare * 9));
                }
                case TAIL -> pose.mulPose(Axis.YP.rotationDegrees(6 * breath + step * 16 + hit * 9));
                case JAW -> pose.mulPose(Axis.XP.rotationDegrees(3 * (1 + breath) + hit * 24));
                case SIEGE -> {
                    pose.translate(0, height * .023 * prepare, -height * .104 * hit);
                    pose.mulPose(Axis.XP.rotationDegrees(-9 * hit - prepare * 3));
                }
            }
            pose.translate(-part.x, -part.y, -part.z);
            part.mesh.emit(pose.last(), out, false);
            pose.popPose();
        }
    }
}
