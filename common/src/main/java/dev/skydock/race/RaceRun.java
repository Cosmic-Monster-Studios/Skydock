package dev.skydock.race;

import dev.skydock.ship.ShipPose;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;

/** One run on a course: its frozen layout, the clock at each gate passage, its ghost samples, and the rules that void or assist it. */
final class RaceRun {
    /** Ticks allowed between gates (120 s). */
    static final int TIMEOUT = 2400;
    /** The farthest the helm may move in one tick, in blocks. */
    static final int JUMP = 32;
    /** How long a check-in at a start gate holds, in ticks (5 minutes). */
    static final int CHECK_IN = 6000;
    /** How far from the helm gates are checked, in blocks. */
    static final int GATE_RANGE = 48;

    enum Event { GATE, LAP, FINISH }

    final UUID ship, pilot, course;
    final ResourceKey<Level> dimension;
    final List<Courses.Gate> lap;
    final int laps;
    final String tier;
    final long fingerprint;
    final double length, par;
    final boolean eligible;
    final double startTick;
    final long startedAt;

    boolean clean = true;
    int[] bestSplits = new int[0];
    double lastGateTick;
    final List<GhostTrack.Sample> samples = new ArrayList<>();

    private final List<Integer> passages = new ArrayList<>();
    private final List<Integer> lapTimes = new ArrayList<>();
    private int next = 1, lapNumber = 1;

    RaceRun(UUID ship, UUID pilot, UUID course, ResourceKey<Level> dimension, List<Courses.Gate> lap, int laps, String tier,
            double topSpeedBpt, double startTick, long startedAt) {
        this.ship = ship; this.pilot = pilot; this.course = course; this.dimension = dimension;
        this.lap = List.copyOf(lap); this.laps = laps; this.tier = tier;
        this.fingerprint = Courses.fingerprint(this.lap, laps);
        this.length = Courses.lapLength(this.lap) * laps;
        this.eligible = Medals.eligible(ringGates(), length, Courses.headingChange(this.lap));
        this.par = Medals.par(length, topSpeedBpt);
        this.startTick = startTick; this.startedAt = startedAt;
        this.lastGateTick = startTick;
        if (this.lap.size() < 2) next = 0;
    }

    Courses.Gate nextGate() { return lap.get(next); }
    /** The index into the lap of the gate to pass next; 0 is the start gate. */
    int next() { return next; }
    int lapNumber() { return lapNumber; }
    int ringGates() { return lap.size() - 1; }

    /** Records a passage of the next gate at {@code tick}: the start gate ends a lap, or the run after its last lap. */
    Event pass(double tick) {
        int at = elapsed(tick);
        passages.add(at);
        lastGateTick = tick;
        if (next != 0) {
            next = (next + 1) % lap.size();
            return Event.GATE;
        }
        int lapStart = lapTimes.stream().mapToInt(Integer::intValue).sum();
        lapTimes.add(at - lapStart);
        if (lapNumber >= laps) return Event.FINISH;
        lapNumber++;
        next = lap.size() > 1 ? 1 : 0;
        return Event.LAP;
    }

    /** Centiseconds since the start crossing. */
    int elapsed(double tick) { return (int) Math.round((tick - startTick) * 5); }

    List<Integer> lapTimes() { return List.copyOf(lapTimes); }
    OptionalInt lastLap() { return lapTimes.isEmpty() ? OptionalInt.empty() : OptionalInt.of(lapTimes.getLast()); }
    OptionalInt bestLap() { return lapTimes.stream().mapToInt(Integer::intValue).min(); }
    int[] splits() { return passages.stream().mapToInt(Integer::intValue).toArray(); }
    /** The time of the latest passage, which is the run's time once it has finished. */
    int total() { return passages.isEmpty() ? 0 : passages.getLast(); }

    /** The latest passage against the best run's at the same passage; empty when the best run has none there. */
    OptionalInt split() {
        int i = passages.size() - 1;
        if (i < 0 || i >= bestSplits.length) return OptionalInt.empty();
        return OptionalInt.of(passages.get(i) - bestSplits[i]);
    }

    /** Adds the ship pivot's pose relative to the start gate block, while the track has room. */
    void sample(ShipPose pose, BlockPos origin) {
        if (samples.size() >= GhostTrack.MAX_SAMPLES) return;
        samples.add(new GhostTrack.Sample(pose.x() - origin.getX(), pose.y() - origin.getY(), pose.z() - origin.getZ(), pose.yaw()));
    }

    /** Whether tick {@code now} takes a ghost sample: sample {@code i} is the pose at {@code startedAt + i × PERIOD}. */
    static boolean sampleDue(long startedAt, long now) { return (now - startedAt) % GhostTrack.PERIOD == 0; }

    /** The helm cell's centre in the world at a pose, as {@code Ship.blockToWorld}. */
    static Vec3 helm(ShipPose pose, Vec3 pivot, BlockPos helm) { return pose.toWorld(Vec3.atCenterOf(helm).subtract(pivot)); }

    /**
     * Why the run is void, as a lang key, or null when it stands. Summons are reported separately. Leaving the helm, a dock, an unlaunch and a
     * dimension change share one message, as the ship manager clears the pilot before the race loop can tell them apart.
     */
    static String voidReason(boolean shipActive, boolean samePilot, boolean sameDimension, double helmJump, double ticksSinceGate) {
        if (!shipActive || !samePilot || !sameDimension) return "message.skydock.race_void_helm";
        if (helmJump > JUMP) return "message.skydock.race_void_jump";
        if (ticksSinceGate > TIMEOUT) return "message.skydock.race_void_timeout";
        return null;
    }

    /** Cruise, a heading lock or any autopilot mode makes a run assisted; altitude hold is not an input, so it is allowed. */
    static boolean assisted(boolean cruise, double headingLock, int autopilotMode) {
        return cruise || !Double.isNaN(headingLock) || autopilotMode != 0;
    }

    /** Whether the pilot checked in at this start gate within {@link #CHECK_IN} ticks. */
    static boolean checkedIn(GlobalPos checkedAt, long checkedTick, GlobalPos start, long now) {
        return checkedAt != null && checkedAt.equals(start) && now >= checkedTick && now - checkedTick <= CHECK_IN;
    }
}
