package dev.skydock.ship;

import net.minecraft.world.phys.Vec3;
import java.util.ArrayDeque;

/** A short server-timestamped buffer, rather than repeatedly chasing the newest packet. */
public final class ShipMotion {
    private record Sample(long tick, ShipPose pose, Vec3 velocity, double yawVelocity) {}
    private final ArrayDeque<Sample> samples = new ArrayDeque<>();
    private double cursor;
    /** Since when the ship has stood where the oldest sample has her: that sample's tick, or earlier when she rested longer than the buffer reaches. */
    private long restedSince;
    public double time() { return cursor; }
    public long latestTick(long fallback) { return samples.isEmpty() ? fallback : samples.getLast().tick; }
    /**
     * The newest server pose received, or {@code fallback} before any. The drawn pose ({@link #advance}) trails it by at least two
     * ticks, and by up to twelve once a stall on either side has let the cursor fall behind.
     */
    public ShipPose latest(ShipPose fallback) { return samples.isEmpty() ? fallback : samples.getLast().pose; }
    /**
     * Whether the pose at this time is known. A resting ship is sent only once every 20 ticks, so a player on a slow connection sees her
     * as she was before the oldest sample; as long as she has not moved since, that is still where she is.
     */
    public boolean contains(double time) { return !samples.isEmpty() && time >= restedSince && time <= samples.getLast().tick + 2; }
    /** A move this far between samples is a jump (a summon), not flight; interpolating it would streak the hull across the map. */
    static final double JUMP = 32;
    public void accept(long tick, ShipPose pose, Vec3 velocity, double yawVelocity) {
        if (!samples.isEmpty() && tick <= samples.getLast().tick) return;
        if (!samples.isEmpty()) {
            ShipPose last = samples.getLast().pose;
            if (Math.abs(pose.x() - last.x()) + Math.abs(pose.y() - last.y()) + Math.abs(pose.z() - last.z()) > JUMP) samples.clear();
        }
        if (samples.isEmpty() || cursor < tick - 12 || cursor > tick + 3) cursor = tick - 3;
        if (samples.isEmpty()) restedSince = tick;
        samples.addLast(new Sample(tick, pose, velocity, yawVelocity));
        while (samples.size() > 20) {
            ShipPose dropped = samples.removeFirst().pose;
            if (!dropped.equals(samples.getFirst().pose)) restedSince = samples.getFirst().tick;
        }
    }
    public ShipPose advance() {
        if (samples.isEmpty()) throw new IllegalStateException("No ship motion samples");
        cursor = Math.min(cursor + 1, samples.getLast().tick + 2);
        return sample(cursor);
    }
    public ShipPose sample(double time) {
        Sample before = samples.getFirst();
        if (time <= before.tick) return before.pose;
        for (Sample after : samples) {
            if (after.tick >= time) return before.pose.interpolate(after.pose, (time - before.tick) / (after.tick - before.tick));
            before = after;
        }
        double extra = Math.clamp(time - before.tick, 0, 2);
        return new ShipPose(before.pose.x() + before.velocity.x * extra, before.pose.y() + before.velocity.y * extra,
                before.pose.z() + before.velocity.z * extra, before.pose.yaw() + before.yawVelocity * extra);
    }
}
