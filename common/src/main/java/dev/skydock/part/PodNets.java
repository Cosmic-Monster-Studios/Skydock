package dev.skydock.part;

import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** Rope nets aboard a ship catch drifting cargo pods: which net cell a pod touches, and whether it still hangs there. */
public final class PodNets {
    private PodNets() {}

    /** Only a drifting pod is caught, by any net box it overlaps; a landed or already netted pod is not. */
    static boolean catches(AABB pod, List<AABB> netBoxes, boolean drifting) {
        if (!drifting) return false;
        for (AABB box : netBoxes) if (box.intersects(pod)) return true;
        return false;
    }
    /** The first net cell of {@code ship} whose whole cell, at the ship's pose, overlaps the drifting pod's world box. */
    public static Optional<BlockPos> find(Ship ship, AABB podWorld, Predicate<BlockState> net) {
        ShipPose.Transform transform = ship.transform();
        Vec3 center = ship.center();
        AABB local = transform.toLocal(podWorld).move(center);
        for (BlockPos p : BlockPos.betweenClosed(
                new BlockPos(Math.max(0, Mth.floor(local.minX)), Math.max(0, Mth.floor(local.minY)), Math.max(0, Mth.floor(local.minZ))),
                new BlockPos(Math.min(ship.tier.width - 1, Mth.floor(local.maxX)), Math.min(ship.tier.height - 1, Mth.floor(local.maxY)), Math.min(ship.tier.length - 1, Mth.floor(local.maxZ))))) {
            if (!net.test(ship.state(p))) continue;
            AABB cell = transform.toWorld(new AABB(p).move(center.scale(-1)));
            if (catches(podWorld, List.of(cell), true)) return Optional.of(p.immutable());
        }
        return Optional.empty();
    }
    /** A netted pod stays only while its ship is here and its net cell still holds a net. */
    public static boolean stillNetted(Ship ship, BlockPos cell, Predicate<BlockState> net) {
        return ship != null && net.test(ship.state(cell));
    }
}
