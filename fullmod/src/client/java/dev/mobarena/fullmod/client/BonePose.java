package dev.mobarena.fullmod.client;

import net.minecraft.client.model.geom.ModelPart;

/** Immutable, model-independent pose. Joint offsets use pixels; root offsets use blocks. */
public record BonePose(Joint head, Joint body, Joint rightArm, Joint leftArm, Joint rightLeg, Joint leftLeg,
                       float x, float y, float z, float pitch, float yaw, float roll, float weight) {
    public record Joint(float x, float y, float z, float pitch, float yaw, float roll) {
        public static final Joint ZERO = new Joint(0, 0, 0, 0, 0, 0);

        public static Joint rotation(float pitch, float yaw, float roll) {
            return new Joint(0, 0, 0, pitch, yaw, roll);
        }

        public void apply(ModelPart part, float amount) {
            part.x += x * amount;
            part.y += y * amount;
            part.z += z * amount;
            part.xRot += pitch * amount;
            part.yRot += yaw * amount;
            part.zRot += roll * amount;
        }
    }

    public static final BonePose REST = new BonePose(Joint.ZERO, Joint.ZERO, Joint.ZERO, Joint.ZERO,
            Joint.ZERO, Joint.ZERO, 0, 0, 0, 0, 0, 0, 0);

    public boolean active() { return weight > .001F; }
}
