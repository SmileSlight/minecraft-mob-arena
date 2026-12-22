package dev.mobarena.fullmod.client.rig;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.Map;

/** Approved archer walk, run and sprint, retargeted by art/motion_lab/export_skeleton_gaits.py. */
final class SkeletonGaits {
    private static final String RESOURCE = "/assets/mobarena/animations/skeleton.gaits";
    private static final int CHANNELS = 6; // ModelPart translation (px), then rotation (rad)
    private static final Tracks DATA = load();

    private SkeletonGaits() {}

    private record Tracks(String[] bones, float[] walk, float[] run, float[] sprint) {}

    private static Tracks load() {
        var stream = SkeletonGaits.class.getResourceAsStream(RESOURCE);
        if (stream == null) return null; // Standalone rig probes may have no client resources.
        try (var in = new DataInputStream(new BufferedInputStream(stream))) {
            if (in.readInt() != 0x534b4731) throw new IOException("Expected SKG1");
            String[] bones = new String[in.readUnsignedByte()];
            if (bones.length == 0 || bones.length > 64) throw new IOException("Invalid archer rig");
            for (int i = 0; i < bones.length; i++) bones[i] = in.readUTF();
            int width = bones.length * CHANNELS;
            return new Tracks(bones, read(in, width), read(in, width), read(in, width));
        } catch (IOException e) {
            System.getLogger(SkeletonGaits.class.getName()).log(System.Logger.Level.WARNING,
                    "Keeping the procedural gait because the archer clips could not be read", e);
            return null;
        }
    }

    private static float[] read(DataInputStream in, int width) throws IOException {
        int frames = in.readUnsignedShort();
        if (frames < 2 || frames > 512) throw new IOException("Invalid gait length");
        float[] values = new float[frames * width];
        for (int i = 0; i < values.length; i++) values[i] = in.readShort() / 8192F;
        return values;
    }

    /** Blend out the whole procedural L1 pose once, then crossfade the three clips on the same foot phase. */
    static void apply(Map<String, BoneTransform.Mutable> accum, float cycle,
                      float slow, float fast, float weight) {
        if (DATA == null || !(weight > 0) || !Float.isFinite(cycle)
                || !Float.isFinite(slow) || !Float.isFinite(fast)) return;
        weight = Math.min(weight, 1F);
        slow = Math.clamp(slow, 0F, 1F);
        fast = Math.clamp(fast, 0F, 1F - slow);
        cycle -= (float) Math.floor(cycle);
        for (String key : DATA.bones) {
            var pose = accum.computeIfAbsent(key, ignored -> new BoneTransform.Mutable());
            pose.blendWith(BoneTransform.IDENTITY, weight);
        }
        add(accum, DATA.walk, cycle, slow * weight);
        add(accum, DATA.run, cycle, (1F - slow - fast) * weight);
        add(accum, DATA.sprint, cycle, fast * weight);
    }

    // The exporter checks every loop for discontinuities before packing the Euler channels.
    // No frame allocation or time cursor; weapon sockets and costume request identical samples.
    private static void add(Map<String, BoneTransform.Mutable> accum, float[] clip, float cycle, float weight) {
        if (weight <= 0F) return;
        int width = DATA.bones.length * CHANNELS;
        float phase = cycle * (clip.length / width);
        int frame = (int) phase;
        int a = frame * width % clip.length;
        int b = (a + width) % clip.length;
        float t = weight * (phase - frame);
        float s = weight - t;
        for (String key : DATA.bones) {
            var pose = accum.get(key);
            pose.tx += clip[a] * s + clip[b] * t;
            pose.ty += clip[a+1] * s + clip[b+1] * t;
            pose.tz += clip[a+2] * s + clip[b+2] * t;
            pose.rx += clip[a+3] * s + clip[b+3] * t;
            pose.ry += clip[a+4] * s + clip[b+4] * t;
            pose.rz += clip[a+5] * s + clip[b+5] * t;
            a += CHANNELS;
            b += CHANNELS;
        }
    }
}
