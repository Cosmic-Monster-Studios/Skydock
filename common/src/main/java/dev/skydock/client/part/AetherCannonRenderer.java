package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.client.ClientPartEvents;
import dev.skydock.client.PartContext;
import dev.skydock.client.ShipPartRenderer;
import dev.skydock.gun.AetherCannonBlock;
import dev.skydock.gun.CannonAim;
import dev.skydock.gun.CannonBlockEntity;
import dev.skydock.network.PartNetwork;
import dev.skydock.ship.Ship;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.Map;
import java.util.UUID;

/**
 * Turns the cannon's barrel about its pivot over the static mount of its block model. A manned cannon points where its crew member's
 * synced head rotation says, turned into the hull's frame by the hull's interpolated yaw and held to the arc; an unmanned one, and every
 * cannon in the world, rests level along its facing. A shot aboard pulls the barrel back and lets it ease home. While the cannon holds a
 * charge its glass glows full-bright: aboard by the loaded cells the server sends on change, in the world by its block entity's last update.
 */
public final class AetherCannonRenderer implements ShipPartRenderer {
    /** The barrel's pivot in blocks, matching {@code assets-source/blockbench/parts-guns.mjs}. */
    static final float PIVOT_X = 8 / 16f, PIVOT_Y = 9 / 16f, PIVOT_Z = 8 / 16f;
    /** The recoil's pull-back in blocks (the approved model's 3.2 px) and the ticks it takes to ease home. */
    static final double RECOIL = .2, RECOIL_TICKS = 8;

    @Override public int range() { return RANGE_MOVING; }

    @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {
        Direction facing = context.state().getValue(AetherCannonBlock.FACING);
        Ship ship = context.ship();
        float[] view = null;
        double hullYaw = 0, back = 0;
        boolean loaded;
        Minecraft mc = Minecraft.getInstance();
        if (ship != null) {
            Player gunner = gunner(mc, ship, context.cell());
            if (gunner != null) {
                view = new float[] { gunner.getViewYRot(context.partialTick()), gunner.getViewXRot(context.partialTick()) };
                // The interpolated hull yaw, as the ship renderer turns the hull, so the barrel never jitters on a turning ship.
                hullYaw = hullYaw(ship.previousPose.yaw(), ship.pose.yaw(), context.partialTick());
            }
            back = recoil(context.time() - ClientPartEvents.started(ship.id, context.cell(), PartNetwork.CANNON_FIRE));
            loaded = ship.loadedCannons.contains(context.cell());
        } else loaded = mc.level != null && mc.level.getBlockEntity(context.cell()) instanceof CannonBlockEntity cannon && cannon.loaded();
        Vec3 d = direction(facing, view, hullYaw);
        poses.pushPose();
        // The barrel is authored at rest along north (-Z): it pitches, then yaws, about the pivot, after the recoil pulls it back along +Z.
        poses.translate(PIVOT_X, PIVOT_Y, PIVOT_Z);
        poses.mulPose(Axis.YP.rotation((float) SearchlightRenderer.yaw(d)));
        poses.mulPose(Axis.XP.rotation((float) SearchlightRenderer.pitch(d)));
        poses.translate(0, 0, back);
        poses.translate(-PIVOT_X, -PIVOT_Y, -PIVOT_Z);
        PieceBuffers.draw(context, SkydockBlocks.AETHER_CANNON_BARREL.get().defaultBlockState(), poses, buffers);
        // Empty glass shows the barrel's own world-lit tile; loaded, the glow piece covers it at full brightness.
        if (loaded) PieceQuads.draw(SkydockBlocks.AETHER_CANNON_BARREL_GLOW.get().defaultBlockState(), poses, buffers, LightTexture.FULL_BRIGHT);
        poses.popPose();
    }

    /** The player manning the cannon at {@code cell} aboard {@code ship}, from the pose-synced crew; null when nobody mans it or they are not loaded here. */
    private static Player gunner(Minecraft mc, Ship ship, BlockPos cell) {
        if (mc.level == null) return null;
        for (Map.Entry<UUID, BlockPos> crew : ship.seated.entrySet()) {
            if (!cell.equals(crew.getValue())) continue;
            return mc.player != null && mc.player.getUUID().equals(crew.getKey()) ? mc.player : mc.level.getPlayerByUUID(crew.getKey());
        }
        return null;
    }
    /** The hull's yaw in degrees {@code partial} of the way from {@code previous} to {@code yaw}, the short way round. */
    static double hullYaw(double previous, double yaw, float partial) { return previous + Mth.wrapDegrees(yaw - previous) * partial; }
    /**
     * The barrel's aim in the cell's frame: the gunner's {@code view} (world yaw and pitch, null when unmanned) turned back by the hull's
     * {@code hullYaw} and held to the arc, or level along {@code facing} when unmanned.
     */
    static Vec3 direction(Direction facing, float[] view, double hullYaw) {
        if (view == null) return CannonAim.aim(facing, facing.toYRot(), 0);
        return CannonAim.aim(facing, (float) (view[0] - hullYaw), view[1]);
    }
    /** Blocks the barrel is pulled back {@code elapsed} ticks after a shot: the full recoil at once, easing to nothing over eight ticks. */
    static double recoil(double elapsed) {
        if (!(elapsed >= 0) || elapsed >= RECOIL_TICKS) return 0;
        double left = 1 - elapsed / RECOIL_TICKS;
        return RECOIL * left * left;
    }
}
