package dev.skydock.client;

import dev.skydock.ship.Glide;
import dev.skydock.ship.ShipPose;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.*;

class DockingGhostsTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    /** Nothing to glide to: a refusal, so the ghost falls back to the range order. */
    private static final Glide.Choice NONE = Glide.choose(new ShipPose(0, 80, 0, 0), Vec3.ZERO, Optional.empty(), Optional.empty(), 0, false, false, OptionalDouble.empty(), false);

    @Test void oneGhostAtATimeBerthThenPostThenLanding() {
        ShipPose at = new ShipPose(0, 80, 0, 0);
        Optional<ShipPose> berth = Optional.of(new ShipPose(30, 64, 0, 0)), post = Optional.of(new ShipPose(5, 80, 0, 0));
        assertEquals(Glide.Kind.BERTH, DockingGhosts.choose(Optional.empty(), NONE, at, 0, berth, post, OptionalDouble.of(10)).orElseThrow().kind());
        assertEquals(Glide.Kind.POST, DockingGhosts.choose(Optional.empty(), NONE, at, 0, Optional.of(new ShipPose(60, 64, 0, 0)), post, OptionalDouble.of(10)).orElseThrow().kind());
        Glide.Target land = DockingGhosts.choose(Optional.empty(), NONE, at, 0, Optional.empty(), Optional.empty(), OptionalDouble.of(10)).orElseThrow();
        assertEquals(Glide.Kind.LANDING, land.kind()); assertEquals(70, land.pose().y(), 1e-9);
        assertTrue(DockingGhosts.choose(Optional.empty(), NONE, at, .2, Optional.empty(), Optional.empty(), OptionalDouble.of(10)).isEmpty(), "no landing ghost at 4 b/s");
    }
    @Test void theBerthGhostShowsWithin48BlocksHorizontally() {
        ShipPose at = new ShipPose(0, 94, 0, 0);
        assertEquals(Glide.Kind.BERTH, DockingGhosts.choose(Optional.empty(), NONE, at, 0, Optional.of(new ShipPose(47.9, 64, 0, 0)), Optional.empty(), OptionalDouble.empty()).orElseThrow().kind(), "30 up does not count");
        assertTrue(DockingGhosts.choose(Optional.empty(), NONE, at, 0, Optional.of(new ShipPose(48.1, 64, 0, 0)), Optional.empty(), OptionalDouble.empty()).isEmpty());
    }
    @Test void anAdmittedOrRunningGlideShowsItsOwnTarget() {
        ShipPose at = new ShipPose(0, 64, 0, 0);
        Optional<ShipPose> berth = Optional.of(new ShipPose(0, 64, 30, 0)), post = Optional.of(new ShipPose(0, 64, -10, 0));
        Glide.Choice glide = Glide.choose(at, Vec3.ZERO, berth, post, 0, false, false, OptionalDouble.empty(), false);
        assertEquals(Glide.Kind.POST, glide.target().kind(), "the berth 30 blocks away is too far to glide to");
        assertEquals(Glide.Kind.POST, DockingGhosts.choose(Optional.empty(), glide, at, 0, berth, post, OptionalDouble.empty()).orElseThrow().kind(), "not the berth the range order would show");
        assertEquals(Glide.Kind.BERTH, DockingGhosts.choose(Optional.of(new Glide.Target(Glide.Kind.BERTH, berth.get())), glide, at, 0, berth, post, OptionalDouble.empty()).orElseThrow().kind(), "a running glide keeps its own target's ghost");
    }
    @Test void aRunningPostGlideKeepsTheTargetItBeganWith() {
        ShipPose began = new ShipPose(0, 64, -10, 0), now = new ShipPose(1, 64, -4, 15);
        Optional<Glide.Target> running = Optional.of(new Glide.Target(Glide.Kind.POST, began));
        Glide.Target shown = DockingGhosts.choose(running, NONE, now, 0, Optional.empty(), Optional.of(now), OptionalDouble.empty()).orElseThrow();
        assertEquals(Glide.Kind.POST, shown.kind());
        assertEquals(began, shown.pose(), "not the target the post would give from the current heading");
    }
    @Test void dashesEveryBlockAndChevronsEveryTwo() {
        List<Vec3[]> dashes = DockingGhosts.dashes(Vec3.ZERO, new Vec3(10, 0, 0));
        assertEquals(10, dashes.size()); assertEquals(.5, dashes.get(3)[1].x - dashes.get(3)[0].x, 1e-9); assertEquals(3, dashes.get(3)[0].x, 1e-9);
        assertEquals(List.of(new Vec3(2, 0, 0), new Vec3(4, 0, 0), new Vec3(6, 0, 0), new Vec3(8, 0, 0)), DockingGhosts.chevrons(Vec3.ZERO, new Vec3(10, 0, 0)));
        assertEquals(64, DockingGhosts.dashes(Vec3.ZERO, new Vec3(200, 0, 0)).size()); assertEquals(32, DockingGhosts.chevrons(Vec3.ZERO, new Vec3(200, 0, 0)).size());
    }
    @Test void aHullStandingInItsGhostShowsNone() {
        ShipPose berth = new ShipPose(0, 64, 0, 90);
        assertTrue(DockingGhosts.inPlace(berth, berth));
        assertTrue(DockingGhosts.inPlace(new ShipPose(.5, 64.5, .5, 94), berth));
        assertTrue(DockingGhosts.inPlace(new ShipPose(0, 64, 0, -266), berth), "headings compare around the circle");
        assertFalse(DockingGhosts.inPlace(new ShipPose(0, 65.5, 0, 90), berth), "a hull lifted clear sees its berth");
        assertFalse(DockingGhosts.inPlace(new ShipPose(0, 64, 0, 100), berth), "a hull turned away sees its berth");
    }
}
