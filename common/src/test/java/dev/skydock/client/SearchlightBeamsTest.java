package dev.skydock.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skydock.client.part.EngineMotion;
import dev.skydock.client.part.SearchlightRenderer;
import dev.skydock.data.DockTier;
import dev.skydock.engine.EngineDesign;
import dev.skydock.engine.EngineShape;
import dev.skydock.part.SearchlightAim;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.stream.IntStream;
import static org.junit.jupiter.api.Assertions.*;

/** The searchlight beam's strength, sampling clock, nearest-first cap, sample ray and drawn direction, and the off-screen rule for far-reaching parts. */
class SearchlightBeamsTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void beamsAreFaintByDayAndFullAtNightOrInTheDark() {
        assertEquals(.25f, SearchlightBeams.strength(15, 0f), 1e-6);
        assertEquals(1f, SearchlightBeams.strength(15, 1f), 1e-6);
        assertEquals(.625f, SearchlightBeams.strength(12, .5f), 1e-6);
        assertEquals(1f, SearchlightBeams.strength(7, 0f), 1e-6);
    }
    @Test void hitPointsAreResampledTenTimesASecond() {
        assertFalse(SearchlightBeams.stale(100, 101)); assertTrue(SearchlightBeams.stale(100, 102));
        assertTrue(SearchlightBeams.stale(100, 99), "a clock that went back resamples");
    }
    @Test void onlyTheNearestLightsAreKept() {
        SearchlightBeams.Nearest<String> nearest = new SearchlightBeams.Nearest<>(8);
        for (int i = 20; i > 0; i--) nearest.offer("light" + i, i * i);
        assertEquals(IntStream.rangeClosed(1, 8).mapToObj(i -> "light" + i).toList(), nearest.items());
        nearest.clear(); assertTrue(nearest.items().isEmpty());
    }
    @Test void aLampOfferedTwiceInAFrameKeepsOneEntryHoldingTheLastOffer() {
        // A shader's shadow pass draws world block entities a second time before the main pass.
        SearchlightBeams.Nearest<String> nearest = new SearchlightBeams.Nearest<>(3);
        nearest.offer("lamp A", "A first", 4);
        nearest.offer("lamp B", "B", 9);
        nearest.offer("lamp A", "A again", 16);
        assertEquals(java.util.List.of("B", "A again"), nearest.items(), "one entry for A, at its latest distance");
        nearest.offer("lamp C", "C", 1); nearest.offer("lamp D", "D", 25);
        assertEquals(java.util.List.of("C", "B", "A again"), nearest.items(), "a repeat takes no second slot");
        nearest.offer("lamp B", "B nearer", 0);
        assertEquals(java.util.List.of("B nearer", "C", "A again"), nearest.items());
    }
    @Test void aHaloSitsOnePixelFromItsDomeTowardTheCamera() {
        Vec3 dome = new Vec3(10.5, 64.375, -3.5), eye = new Vec3(10.5, 64.375, 6.5);
        assertEquals(0, new Vec3(10.5, 64.375, -3.5 + 1 / 16.0).distanceTo(SearchlightBeams.haloCentre(dome, eye)), 1e-9);
        Vec3 slant = new Vec3(30, 80, 2);
        Vec3 pushed = SearchlightBeams.haloCentre(dome, slant);
        assertEquals(1 / 16.0, pushed.distanceTo(dome), 1e-9);
        assertEquals(0, slant.subtract(dome).normalize().distanceTo(pushed.subtract(dome).normalize()), 1e-9);
        assertEquals(dome, SearchlightBeams.haloCentre(dome, dome), "a camera inside the dome leaves it where it is");
    }
    @Test void aHaloGrowsWithDistanceSoItStaysVisibleFarOff() {
        assertEquals(.3, SearchlightBeams.haloRadius(0), 1e-9);
        assertEquals(.3 + .004 * 100, SearchlightBeams.haloRadius(100), 1e-9);
        assertEquals(128, SearchlightBeams.MAX_HALOS);
    }
    @Test void aWorldLampsBeamLeavesItsBlockNotThePoseItWasDrawnWith() {
        BlockPos pos = new BlockPos(1, 64, -4); Vec3 d = new Vec3(0, -.34, -.94).normalize();
        assertEquals(Vec3.atCenterOf(pos).add(d.scale(SearchlightAim.exit(d))), SearchlightBeams.worldStart(pos, d));
    }
    @Test void theSampleRayLeavesTheLampAtTheNewestPose() {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT; BlockPos lamp = new BlockPos(10, 4, 3);
        ship.blocks.put(lamp, Blocks.STONE.defaultBlockState());
        ship.previousPose = new ShipPose(100, 70, 100, 30); ship.pose = new ShipPose(100.6, 70, 99.7, 31.5);   // 12 b/s and turning
        Vec3 forward = new Vec3(0, -.2, -1).normalize();
        SearchlightBeams.Ray ray = SearchlightBeams.sampleRay(ship, lamp, forward, Vec3.ZERO, Vec3.ZERO);
        Vec3 local = ship.worldToBlock(ray.start()).subtract(Vec3.atCenterOf(lamp));
        assertTrue(Math.max(Math.abs(local.x), Math.max(Math.abs(local.y), Math.abs(local.z))) > .5, "starts outside its own lamp");
        Vec3 exit = Vec3.atCenterOf(lamp).add(forward.scale(SearchlightAim.exit(forward)));
        assertEquals(0, ship.blockToWorld(exit).distanceTo(ray.start()), 1e-9, "starts at the newest pose");
        assertTrue(ship.previousPose.toWorld(exit.subtract(ship.center())).distanceTo(ray.start()) > .5, "not at the drawn, older pose");
        assertEquals(0, ShipPose.rotate(forward, 31.5).distanceTo(ray.direction()), 1e-9);
    }
    @Test void theDrawnBeamTurnsWithTheInterpolatedYawOnly() {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT;
        ship.previousPose = new ShipPose(0, 70, 0, 30); ship.pose = new ShipPose(1, 70, 0, 40);
        Vec3 d = new Vec3(0, -.34, -.94).normalize();
        assertEquals(0, ShipPose.rotate(d, 35).distanceTo(SearchlightBeams.beamDirection(ship, d, .5f)), 1e-9, "the interpolated yaw alone turns it");
        assertEquals(d, SearchlightBeams.beamDirection(null, d, .5f));
    }
    @Test void aLampInTheWorldSamplesTheRayItDraws() {
        Vec3 start = new Vec3(1.5, 64.2, -3.5), direction = new Vec3(0, -.34, -.94).normalize();
        assertEquals(new SearchlightBeams.Ray(start, direction), SearchlightBeams.sampleRay(null, new BlockPos(1, 64, -4), direction, start, direction));
    }
    private static ShipPartRenderer reaching(double blocks) {
        return new ShipPartRenderer() {
            @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {}
            @Override public double reach(BlockState state) { return blocks; }
        };
    }
    @Test void partsThatDrawFarFromTheirBlockStillDrawWhenItsSectionIsHidden() {
        BlockState any = Blocks.STONE.defaultBlockState();
        assertTrue(PartBlockEntityRenderer.offScreen(new SearchlightRenderer(), any), "a world searchlight's beam reaches 64 blocks");
        assertTrue(PartBlockEntityRenderer.offScreen(reaching(96), any), "a harbour beacon");
        assertFalse(PartBlockEntityRenderer.offScreen(reaching(2), any), "within the 2-block margin");
        assertFalse(PartBlockEntityRenderer.offScreen(reaching(0), any));
        assertFalse(PartBlockEntityRenderer.offScreen(null, any), "a block with no part renderer");
    }
    @Test void aRendererReachingTheSmallestFormedEngineExtentDrawsOffScreen() {
        // A formed engine's renderer reaches the engine's extent from its controller; even the smallest is past the 2-block margin.
        int smallest = EngineDesign.ALL.stream().mapToInt(d -> EngineMotion.reach(EngineShape.of(d))).min().orElseThrow();
        assertTrue(smallest > 2);
        assertTrue(PartBlockEntityRenderer.offScreen(reaching(smallest), Blocks.STONE.defaultBlockState()));
    }
    @Test void aBeamThatLandsOnTheGroundEndsFlatOnItSoNoRimStandsAboveThePool() {
        // 20 degrees down onto flat ground: the cone's far rim, square to the beam, would stand above the pool as a grey wedge.
        Vec3 axis = new Vec3(0, -Math.sin(Math.toRadians(20)), -Math.cos(Math.toRadians(20)));
        Vec3 end = new Vec3(4, 70, -15); double radius = 1.7;
        Vec3[] rim = SearchlightBeams.farRim(end, axis, radius, new Vec3(0, 1, 0));
        for (Vec3 point : rim) {
            assertEquals(end.y, point.y, 1e-9);
            assertTrue(point.distanceTo(end) <= radius + 1e-9, "inside the pool");
        }
    }
    @Test void aBeamThatLandsOnNothingEndsInARimSquareToItsAxis() {
        Vec3 axis = new Vec3(0, -.5, -1).normalize(), end = new Vec3(0, 40, -64); double radius = 6.8;
        for (Vec3 point : SearchlightBeams.farRim(end, axis, radius, null)) {
            assertEquals(radius, point.distanceTo(end), 1e-9);
            assertEquals(0, point.subtract(end).dot(axis), 1e-9);
        }
    }
}
