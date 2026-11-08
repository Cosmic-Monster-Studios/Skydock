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

    /** One ship's flutter phase, in cycles, advanced once per frame clock value. */
    private static final class Flutter { double cycles; double time = Double.NaN; }
    private final Map<UUID, Flutter> flutters = ClientShipState.map();

    @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {
        double cycles;
        if (context.ship() == null) cycles = EffectMath.flutterHz(0) * context.time() / 20;
        else {
            Flutter flutter = flutters.computeIfAbsent(context.ship().id, id -> new Flutter());
            if (flutter.time != context.time()) {
                if (!Double.isNaN(flutter.time)) flutter.cycles += EffectMath.flutterHz(context.speed()) * Math.clamp((context.time() - flutter.time) / 20, 0, 1);
                flutter.time = context.time();
            }
            cycles = flutter.cycles;
        }
        List<Vec3> joints = EffectMath.pennantPoints(context.state().getValue(HorizontalDirectionalBlock.FACING), context.airflow(), context.speed(), cycles);
        BlockState segment = SkydockBlocks.SPEED_PENNANT_SEGMENT.get().defaultBlockState();
        for (int i = 0; i + 1 < joints.size(); i++) {
            Vec3 from = joints.get(i), step = joints.get(i + 1).subtract(from);
            double length = step.length();
            if (length < 1e-6) continue;
            poses.pushPose();
            // Joint i, then +Z turned toward joint i + 1: yaw about Y, then elevation about X, keeping the cloth's height upright.
            poses.translate(from.x, from.y, from.z);
            poses.mulPose(Axis.YP.rotation((float) Math.atan2(step.x, step.z)));
            poses.mulPose(Axis.XP.rotation((float) -Math.atan2(step.y, Math.sqrt(step.x * step.x + step.z * step.z))));
            poses.scale(1, 1, (float) (length / SEGMENT));
            poses.translate(-.5, -.5, 0);
            PieceBuffers.draw(context, segment, poses, buffers);
            poses.popPose();
        }
    }
    /** The streamer reaches up to a block beyond its cell. */
    @Override public double reach(BlockState state) { return 1; }
}
