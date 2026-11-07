package dev.skydock.ship;

import dev.skydock.data.DockTier;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** What a launch refusal names when other ships' envelopes overlap the launch envelope. */
class LaunchEnvelopeTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static final AABB LAUNCH = new AABB(54, -60, 0, 86, -40, 40);
    private static final AABB BERTH = new AABB(24, -60, 0, 56, -40, 40);
    /** A ship lying in its berth at x 24-56, its hull ending at x 45, so only the berth reaches into the launch envelope. */
    private static final ShipManager.EnvelopeBlocker IN_BERTH = new ShipManager.EnvelopeBlocker(new AABB(33, -59, 10, 45, -55, 30), BERTH, BERTH);

    private static String refusal(ShipManager.EnvelopeBlocker... blockers) { return ShipManager.envelopeRefusal(LAUNCH, List.of(blockers)); }

    @Test void aHullInTheLaunchEnvelopeIsAShipInTheWay() {
        assertEquals("message.skydock.envelope_occupied", refusal(new ShipManager.EnvelopeBlocker(new AABB(50, -59, 10, 60, -55, 30), BERTH, BERTH)));
    }
    @Test void aShipInItsBerthWhoseBerthAloneOverlapsIsNamedAsTheBerth() {
        assertEquals("message.skydock.envelope_berth", refusal(IN_BERTH));
    }
    @Test void aShipHoveringOutOfItsBerthIsAShipInTheWay() {
        // Three blocks east of its berth: its envelope overlaps the launch, its hull does not, and it is not in its berth.
        assertEquals("message.skydock.envelope_occupied", refusal(new ShipManager.EnvelopeBlocker(new AABB(36, -59, 10, 48, -55, 30), BERTH.move(3, 0, 0), BERTH)));
    }
    @Test void aShipAwayFromItsBerthWhoseEnvelopeOverlapsIsAShipInTheWay() {
        assertEquals("message.skydock.envelope_occupied", refusal(new ShipManager.EnvelopeBlocker(new AABB(40, -59, 10, 52, -55, 30), new AABB(30, -60, 0, 62, -40, 40), new AABB(500, -60, 0, 532, -40, 40))));
    }
    @Test void aRealShipInTheWayWinsOverABerthOnlyOverlap() {
        ShipManager.EnvelopeBlocker hovering = new ShipManager.EnvelopeBlocker(new AABB(60, -59, 10, 70, -55, 30), new AABB(50, -60, 0, 82, -40, 40), new AABB(500, -60, 0, 532, -40, 40));
        assertEquals("message.skydock.envelope_occupied", refusal(IN_BERTH, hovering));
        assertEquals("message.skydock.envelope_occupied", refusal(hovering, IN_BERTH));
    }
    @Test void aShipAtItsBerthPoseHasItsBerthAsItsEnvelope() {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            Ship ship = new Ship(); ship.tier = DockTier.SCOUT; ship.dock = new BlockPos(40, -60, 7); ship.dockFacing = facing;
            ship.blocks.put(new BlockPos(1, 0, 2), Blocks.OAK_PLANKS.defaultBlockState()); ship.blocks.put(new BlockPos(5, 2, 9), Blocks.OAK_PLANKS.defaultBlockState());
            ship.initializePivot(); ship.pose = Ship.berthPose(ship.berthFrame(), BlockPos.ZERO, ship.center());
            AABB envelope = ship.bounds(), berth = ship.berthFrame().envelope();
            assertTrue(new ShipManager.EnvelopeBlocker(new AABB(0, 0, 0, 0, 0, 0), envelope, berth).onlyBerthIn(berth), facing + ": " + envelope + " vs " + berth);
        }
    }
}
