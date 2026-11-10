package dev.skydock.race;

import net.minecraft.util.Mth;
import java.util.ArrayList;
import java.util.List;

/** Pure ghost tracks: a ship's pose sampled twice a second, packed two ints a sample, and played back smoothly. */
public final class GhostTrack {
    public static final int PERIOD = 10, MAX_SAMPLES = 1200, SCALE = 16;
    private GhostTrack() {}

    /** The ship pivot's pose relative to the start gate block's corner. */
    public record Sample(double x, double y, double z, double yaw) {}

    private static long field(double blocks, int bits) {
        long max = (1L << (bits - 1)) - 1, min = -(1L << (bits - 1));
        return Math.max(min, Math.min(max, Math.round(blocks * SCALE))) & ((1L << bits) - 1);
    }

    private static double signed(long value, int bits) {
        long v = value & ((1L << bits) - 1);
        if ((v & (1L << (bits - 1))) != 0) v -= 1L << bits;
        return v / (double) SCALE;
    }

    /** The first 1,200 samples as longs split high then low: bits 63-44 x, 43-24 z, 23-9 y (sixteenths, clamped), 8-0 yaw. */
    public static int[] pack(List<Sample> samples) {
        int n = Math.min(samples.size(), MAX_SAMPLES);
        int[] out = new int[n * 2];
        for (int i = 0; i < n; i++) {
            Sample s = samples.get(i);
            long yaw = Math.round(Mth.positiveModulo(s.yaw(), 360.0) / 360.0 * 512) & 511;
            long packed = field(s.x(), 20) << 44 | field(s.z(), 20) << 24 | field(s.y(), 15) << 9 | yaw;
            out[i * 2] = (int) (packed >>> 32);
            out[i * 2 + 1] = (int) packed;
        }
        return out;
    }

    /** The samples of a packed track; an odd trailing int is ignored. */
    public static List<Sample> unpack(int[] packed) {
        List<Sample> out = new ArrayList<>(packed.length / 2);
        for (int i = 0; i + 1 < packed.length; i += 2) {
            long v = (long) packed[i] << 32 | (packed[i + 1] & 0xffffffffL);
            out.add(new Sample(signed(v >>> 44, 20), signed(v >>> 9, 15), signed(v >>> 24, 20), (v & 511) * 360.0 / 512));
        }
        return out;
    }

    /** The track's length in seconds. */
    public static double duration(List<Sample> samples) { return (samples.size() - 1) / 2.0; }

    private static double spline(double p0, double p1, double p2, double p3, double t) {
        return .5 * (2 * p1 + (p2 - p0) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (3 * p1 - p0 - 3 * p2 + p3) * t * t * t);
    }

    /** The pose at a time: a uniform Catmull-Rom through the samples, held at the first and last, yaw turning the short way. */
    public static Sample at(List<Sample> samples, double seconds) {
        int last = samples.size() - 1;
        double index = Math.max(0, Math.min(last, seconds * 2));
        int i = Math.min((int) Math.floor(index), Math.max(last - 1, 0));
        double t = index - i;
        Sample a = samples.get(Math.max(i - 1, 0)), b = samples.get(i), c = samples.get(Math.min(i + 1, last)), d = samples.get(Math.min(i + 2, last));
        double yb = b.yaw();
        return new Sample(spline(a.x(), b.x(), c.x(), d.x(), t), spline(a.y(), b.y(), c.y(), d.y(), t), spline(a.z(), b.z(), c.z(), d.z(), t),
                spline(yb + Mth.wrapDegrees(a.yaw() - yb), yb, yb + Mth.wrapDegrees(c.yaw() - yb), yb + Mth.wrapDegrees(d.yaw() - yb), t));
    }
}
