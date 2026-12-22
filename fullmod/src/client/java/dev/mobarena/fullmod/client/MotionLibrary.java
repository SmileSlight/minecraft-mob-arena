package dev.mobarena.fullmod.client;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPInputStream;

/** Immutable, lazily loaded motion_lab clips. All times in this file are source frames. */
final class MotionLibrary {
    private static final float[] REST = {0,0,0, 0,0,0,1, 1,1,1};
    private static final Map<String, Rig> CACHE = new ConcurrentHashMap<>();

    private MotionLibrary() {}

    record Bone(String name, String parent, float[] offset, float[] rotation) {}
    record Rig(List<Bone> bones, Map<String, Clip> clips) {}

    static Rig get(String style) {
        if (style == null || style.isEmpty()) return null;
        Rig rig = CACHE.get(style);
        if (rig != null) return rig;
        if (!style.matches("[a-z0-9_]{1,64}")) return null;
        return CACHE.computeIfAbsent(style, MotionLibrary::load);
    }

    static final class Clip {
        private final String id, skillId;
        private final int frames, fps, contact;
        private final boolean loop;
        private final Track[] tracks;

        private Clip(DataInputStream in, int bones) throws IOException {
            id = string(in);
            skillId = string(in);
            frames = in.readUnsignedShort();
            fps = in.readUnsignedByte();
            contact = in.readShort();
            loop = in.readBoolean();
            if (frames < 2 || frames > 4096 || fps == 0 || contact < -1 || contact >= frames)
                throw new IOException("Invalid frame range in " + id);
            tracks = new Track[bones];
            int count = in.readUnsignedShort();
            if (count > bones) throw new IOException("Excess tracks in " + id);
            for (int i = 0; i < count; i++) {
                int joint = in.readUnsignedShort();
                if (joint >= bones || tracks[joint] != null) throw new IOException("Invalid joint in " + id);
                int mask = in.readUnsignedShort();
                if (mask != 0) tracks[joint] = readTrack(in, mask, frames);
            }
        }

        String id() { return id; }
        String skillId() { return skillId; }
        int frames() { return frames; }
        int fps() { return fps; }
        int contact() { return contact; }
        boolean loop() { return loop; }

        /** Output is a bind-relative delta: XYZ offsets, XYZW quaternion, XYZ scale. */
        void sample(int boneIndex, float normalizedTime, float[] out) {
            Track track = tracks[boneIndex];
            if (track == null) {
                System.arraycopy(REST, 0, out, 0, 10);
                return;
            }
            float t = Float.isFinite(normalizedTime) ? Math.clamp(normalizedTime, 0f, 1f) : 0;
            track.sample(t * (frames - 1), out);
        }
    }

    private record Track(short[] times, float[] values) {
        void sample(float frame, float[] out) {
            int lo = 0, hi = times.length - 1;
            if (hi == 0 || frame <= 0) {
                System.arraycopy(values, 0, out, 0, 10);
                return;
            }
            while (lo + 1 < hi) {
                int mid = (lo + hi) >>> 1;
                if (times[mid] <= frame) lo = mid;
                else hi = mid;
            }
            float t = (frame - times[lo]) / (times[hi] - times[lo]);
            int a = lo * 10, b = hi * 10;
            float dot = 0;
            for (int j = 3; j < 7; j++) dot += values[a+j] * values[b+j];
            // Antipodal quaternions denote the same orientation. Match the
            // short-arc interpolation used by runtime_tracks.py's error test.
            for (int j = 0; j < 10; j++) {
                float end = values[b+j];
                if (j >= 3 && j < 7 && dot < 0) end = -end;
                out[j] = values[a+j] + (end - values[a+j]) * t;
            }
            normalize(out, 0);
        }
    }

    private static void normalize(float[] values, int offset) {
        float sum = 0;
        for (int j = offset + 3; j < offset + 7; j++) sum += values[j] * values[j];
        float inverse = (float)(1. / Math.sqrt(sum));
        for (int j = offset + 3; j < offset + 7; j++) values[j] *= inverse;
    }

    private static Track readTrack(DataInputStream in, int mask, int frames) throws IOException {
        int count = in.readUnsignedShort();
        if (mask >= 1024 || count == 0 || count > frames) throw new IOException("Invalid channel header");
        short[] times = new short[count];
        if (count > 1) {
            for (int i = 0; i < count; i++) {
                times[i] = in.readShort();
                if (i > 0 && times[i] <= times[i-1]) throw new IOException("Unordered keys");
            }
            if (times[0] != 0 || times[count-1] != frames-1) throw new IOException("Missing endpoints");
        }
        float[] values = new float[count * 10];
        for (int i = 0; i < count; i++) System.arraycopy(REST, 0, values, i*10, 10);
        for (int channel = 0; channel < 10; channel++) {
            if ((mask & (1 << channel)) == 0) continue;
            float units = channel < 3 ? 512f : channel < 7 ? 8192f : 4096f;
            int value = 0;
            for (int i = 0; i < count; i++) {
                value += delta(in);
                values[i*10+channel] = REST[channel] + value/units;
            }
        }
        for (int i = 0; i < values.length; i += 10) {
            float norm = 0;
            for (int j = i + 3; j < i + 7; j++) norm += values[j] * values[j];
            if (norm < .99f || norm > 1.01f) throw new IOException("Invalid quaternion");
            normalize(values, i);
        }
        return new Track(times, values);
    }

    private static int delta(DataInputStream in) throws IOException {
        int value = 0;
        for (int shift = 0; shift < 32; shift += 7) {
            int b = in.readUnsignedByte();
            value |= (b & 127) << shift;
            if (b < 128) return (value >>> 1) ^ -(value & 1);
        }
        throw new IOException("Invalid delta");
    }

    private static String string(DataInputStream in) throws IOException {
        byte[] data = new byte[in.readUnsignedByte()];
        in.readFully(data);
        return new String(data, StandardCharsets.US_ASCII);
    }

    private static float[] vector(DataInputStream in) throws IOException {
        return new float[]{in.readFloat(), in.readFloat(), in.readFloat()};
    }

    private static Rig load(String style) {
        var raw = MotionLibrary.class.getResourceAsStream("/assets/mobarena/motion/" + style + ".mtn");
        if (raw == null) return null;
        try (raw; var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)))) {
            if (in.readInt() != 0x4d544e31 || !string(in).equals(style)) throw new IOException("Invalid MTN1 header");
            int boneCount = in.readUnsignedShort(), clipCount = in.readUnsignedShort();
            if (boneCount < 1 || boneCount > 512 || clipCount < 1 || clipCount > 256)
                throw new IOException("Invalid rig dimensions");
            var bones = new ArrayList<Bone>(boneCount);
            for (int i = 0; i < boneCount; i++) {
                String name = string(in);
                int parent = in.readShort();
                if (parent >= i || (i == 0 ? parent != -1 : parent < 0))
                    throw new IOException("Invalid parent for " + name);
                bones.add(new Bone(name, parent == -1 ? null : bones.get(parent).name(), vector(in), vector(in)));
            }
            var clips = new LinkedHashMap<String, Clip>();
            for (int i = 0; i < clipCount; i++) {
                Clip clip = new Clip(in, boneCount);
                if (clips.put(clip.id(), clip) != null) throw new IOException("Duplicate clip " + clip.id());
            }
            if (in.read() != -1) throw new IOException("Trailing motion data");
            return new Rig(List.copyOf(bones), Collections.unmodifiableMap(clips));
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to load animation for " + style, ex);
        }
    }
}
