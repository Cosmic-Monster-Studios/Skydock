package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.client.ClientShipState;
import dev.skydock.client.EffectMath;
import dev.skydock.client.PartContext;
import dev.skydock.client.ShipPartRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Draws the speed pennant's streamer: it streams back against the airflow and stretches out with speed, and hangs and sways at rest. */
public final class SpeedPennantRenderer implements ShipPartRenderer {
    /** The segment piece's length along +Z from its joint at (8, 8, 0) px to the next joint, in blocks. */
    private static final double SEGMENT = EffectMath.PENNANT_LENGTH / EffectMath.PENNANT_SEGMENTS;
    /**
     * Each segment overlaps the next by 0.8 px, and every segment's cloth is the same 7.9-8.1 px panel, so in a straight streamer the
     * two side faces of consecutive segments would lie in one plane and z-fight. Odd segments are drawn this much thicker about the
     * cloth's centre plane (0.4 px instead of 0.2), which puts their side faces 0.1 px outside their neighbours'.
     */
    static final float ODD_THICKNESS = 2;

    /** One ship's flutter phase, in cycles, advanced at most once per frame clock value. */
    static final class Flutter {
        double cycles; double time = Double.NaN;
        /**
         * The phase at frame time {@code time} (ticks): the first call only stores the time; a new time adds {@code hz} × the elapsed
         * seconds, clamped to 0..1 so a pause, a hitch or a clock that steps back never whirls the cloth; the same time adds nothing.
         */
        double advance(double time, double hz) {
            if (time != this.time) {
                if (!Double.isNaN(this.time)) cycles += hz * Math.clamp((time - this.time) / 20, 0, 1);
                this.time = time;
            }
            return cycles;
        }
    }
    private final Map<UUID, Flutter> flutters = ClientShipState.map();

    @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {
        double cycles = context.ship() == null ? EffectMath.flutterHz(0) * context.time() / 20
                : flutters.computeIfAbsent(context.ship().id, id -> new Flutter()).advance(context.time(), EffectMath.flutterHz(context.speed()));
        List<Vec3> joints = EffectMath.pennantPoints(context.state().getValue(HorizontalDirectionalBlock.FACING), context.airflow(), context.speed(), cycles);
        BlockState segment = SkydockBlocks.SPEED_PENNANT_SEGMENT.get().defaultBlockState();
        for (int i = 0; i + 1 < joints.size(); i++) {
            poses.pushPose();
            if (segmentPose(poses, joints.get(i), joints.get(i + 1), i)) PieceBuffers.draw(context, segment, poses, buffers);
            poses.popPose();
        }
    }
    /**
     * Moves {@code poses} so the segment piece, authored along +Z from its joint at (8, 8, 0) px to the next at (8, 8, 3.2) px, runs from
     * {@code from} to {@code to}: yaw about Y, then elevation about X, which keeps the cloth's height in the vertical plane through the step
     * (no roll), and Z scaled to the step's length. Segment {@code index} is {@link #ODD_THICKNESS} times as thick when odd. False,
     * leaving {@code poses} unchanged, for a step too short to aim.
     */
    static boolean segmentPose(PoseStack poses, Vec3 from, Vec3 to, int index) {
        Vec3 step = to.subtract(from);
        double length = step.length();
        if (length < 1e-6) return false;
        poses.translate(from.x, from.y, from.z);
        poses.mulPose(Axis.YP.rotation((float) Math.atan2(step.x, step.z)));
        poses.mulPose(Axis.XP.rotation((float) -Math.atan2(step.y, Math.sqrt(step.x * step.x + step.z * step.z))));
        poses.scale(index % 2 == 1 ? ODD_THICKNESS : 1, 1, (float) (length / SEGMENT));
        poses.translate(-.5, -.5, 0);
        return true;
    }
    /** The streamer reaches up to a block beyond its cell. */
    @Override public double reach(BlockState state) { return 1; }
}
