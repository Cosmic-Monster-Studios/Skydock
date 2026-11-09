package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.client.PartContext;
import dev.skydock.client.SearchlightBeams;
import dev.skydock.client.ShipPartRenderer;
import dev.skydock.client.ShipPartRenderers;
import dev.skydock.part.SearchlightAim;
import dev.skydock.part.SearchlightBlock;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Turns a searchlight to its aim over the static base of its block model: the yoke in yaw about the cell's vertical axis, the drum
 * and lens in yaw and then in pitch about the trunnions through the cell centre. Aboard, the aim follows the pilot's look; with nobody
 * at the helm, and in the world, the lamp rests on its idle beam. The lens glows full-bright while the lamp is lit, and a lit lamp offers
 * its beam to {@link SearchlightBeams}: from the drawn lens, along the aim turned by the hull's interpolated yaw.
 */
public final class SearchlightRenderer implements ShipPartRenderer {
    @Override public int range() { return RANGE_LIGHT; }
    /** The beam reaches {@link SearchlightAim#RANGE} blocks, so the hull's frustum box and the world render box widen by that much. */
    @Override public double reach(BlockState state) { return SearchlightAim.RANGE; }

    @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {
        Direction facing = context.state().getValue(SearchlightBlock.FACING);
        Ship ship = context.ship();
        Vec3 look = null;
        double yaw = 0;
        if (ship != null && ship.pilot != null) {
            Minecraft mc = Minecraft.getInstance();
            Player pilot = mc.level == null ? null : mc.level.getPlayerByUUID(ship.pilot);
            if (pilot != null) {
                look = pilot.getViewVector(context.partialTick());
                // The interpolated hull yaw, as the ship renderer turns the hull; never this viewer's camera tilt, so every viewer sees one aim.
                yaw = ship.previousPose.yaw() + Mth.wrapDegrees(ship.pose.yaw() - ship.previousPose.yaw()) * context.partialTick();
            }
        }
        Vec3 d = direction(facing, look, yaw);
        float turn = (float) yaw(d), tip = (float) pitch(d);
        poses.pushPose();
        poses.translate(.5, .5, .5);
        poses.mulPose(Axis.YP.rotation(turn));
        poses.translate(-.5, -.5, -.5);
        PieceBuffers.draw(context, SkydockBlocks.SEARCHLIGHT_YOKE.get().defaultBlockState(), poses, buffers);
        poses.translate(.5, .5, .5);
        poses.mulPose(Axis.XP.rotation(tip));
        poses.translate(-.5, -.5, -.5);
        PieceBuffers.draw(context, SkydockBlocks.SEARCHLIGHT_HEAD.get().defaultBlockState(), poses, buffers);
        var lens = SkydockBlocks.SEARCHLIGHT_LENS.get().defaultBlockState();
        boolean lit = context.state().getValue(SearchlightBlock.LIT);
        if (lit) PieceQuads.draw(lens, poses, buffers, EngineRenderer.FULL_BRIGHT);
        else PieceBuffers.draw(context, lens, poses, buffers);
        // The drum pose carries the authored north (-Z) onto the aim, so the beam leaves the lens as drawn, just outside the cell.
        Vector3f lensExit = lit && ship != null ? poses.last().pose().transformPosition(new Vector3f(.5f, .5f, (float) (.5 - SearchlightAim.exit(d)))) : null;
        poses.popPose();
        if (lit) {
            // Aboard, poses is relative to the camera and carries the hull's interpolated pose. A world lamp starts from its block, since
            // a second pass (a shader's shadow pass) may hand it a rotated pose. The direction never comes from poses: it carries this viewer's tilt.
            Vec3 start = ship == null ? SearchlightBeams.worldStart(context.cell(), d)
                    : Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().add(lensExit.x, lensExit.y, lensExit.z);
            SearchlightBeams.offerBeam(ship, context.cell(), d, start, SearchlightBeams.beamDirection(ship, d, context.partialTick()),
                    ShipPartRenderers.skyLight(context), context.night());
        }
    }

    /** The aim in the cell's frame: the pilot's world {@code look} (null with no pilot) turned back by the hull's {@code yaw} in degrees. */
    static Vec3 direction(Direction facing, Vec3 look, double yaw) {
        return look == null ? SearchlightAim.idle(facing) : SearchlightAim.aim(facing, ShipPose.rotate(look, -yaw));
    }
    /** Radians about +Y that carry the pieces' authored north (-Z) to the aim's heading. */
    static double yaw(Vec3 d) { return Math.atan2(-d.x, -d.z); }
    /** Radians about +X that tip the authored north up to the aim's elevation; negative points down. */
    static double pitch(Vec3 d) { return Math.asin(Mth.clamp(d.y, -1, 1)); }
}
