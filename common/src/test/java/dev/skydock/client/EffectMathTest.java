package dev.skydock.client;

import dev.skydock.block.EngineKind;
import dev.skydock.block.Era;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import dev.skydock.fuzz.Fuzz;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

/** Smoke rates, colours, where engines and smokestacks may puff from, the conduit pulse and the pennant's shape. */
class EffectMathTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    /** Furnace = old Brass, blast furnace = old Turbine, smoker = a formed aether drive (no old-engine exhaust), bricks = stack. */
    private static final EffectMath.Parts PARTS = new EffectMath.Parts(
            s -> s.is(Blocks.FURNACE) || s.is(Blocks.BLAST_FURNACE),
            s -> s.is(Blocks.FURNACE) || s.is(Blocks.BLAST_FURNACE) || s.is(Blocks.SMOKER),
            s -> s.is(Blocks.BRICKS),
            s -> s.is(Blocks.BLAST_FURNACE) ? EngineKind.TURBINE : s.is(Blocks.SMOKER) ? EngineKind.AETHER_DRIVE : EngineKind.BRASS,
            s -> 0);

    private static BlockState engine(Direction facing) { return Blocks.FURNACE.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, facing); }
    private static void assertNear(Vec3 expected, Vec3 actual) {
        assertTrue(expected.distanceTo(actual) < 1e-9, () -> "expected " + expected + " but was " + actual);
    }

    @Test void engineSmokeFollowsTheTable() {
        assertEquals(1, EffectMath.engineSmokeRate(true, false, 0, false), 1e-9, "FUELLED at STOP");
        assertEquals(4, EffectMath.engineSmokeRate(true, true, .5, false), 1e-9, "HALF");
        assertEquals(8, EffectMath.engineSmokeRate(true, true, 1, false), 1e-9, "FULL");
        assertEquals(12, EffectMath.engineSmokeRate(true, true, 1, true), 1e-9, "FLANK");
        assertEquals(0, EffectMath.engineSmokeRate(false, false, 0, false), 1e-9, "not FUELLED");
    }
    @Test void stacksFollowTheirTable() {
        assertEquals(1, EffectMath.stackRate(true, false, 0, false), 1e-9);
        assertEquals(4, EffectMath.stackRate(true, true, .5, false), 1e-9);
        assertEquals(8, EffectMath.stackRate(true, true, 1, false), 1e-9);
        assertEquals(10, EffectMath.stackRate(true, true, 1, true), 1e-9);
        assertEquals(0, EffectMath.stackRate(false, true, 1, false), 1e-9);
    }
    @Test void kindsPickColourAndErasPickSmoke() {
        assertEquals(0xE8A63A, EffectMath.kindColour(EngineKind.BRASS)); assertEquals(0xE8A63A, EffectMath.kindColour(EngineKind.STEAM_SMALL));
        assertEquals(0xD9733B, EffectMath.kindColour(EngineKind.COMPOUND)); assertEquals(0xD9733B, EffectMath.kindColour(EngineKind.STEAM_MEDIUM));
        assertEquals(0x9FD8FF, EffectMath.kindColour(EngineKind.TURBINE)); assertEquals(0x9FD8FF, EffectMath.kindColour(EngineKind.OIL_TURBINE));
        assertEquals(0xB36BFF, EffectMath.kindColour(EngineKind.AETHER)); assertEquals(0xB36BFF, EffectMath.kindColour(EngineKind.AETHER_DRIVE));
        assertEquals(EffectMath.Smoke.SOOT, EffectMath.smoke(Era.STEAM)); assertEquals(EffectMath.Smoke.STEAM, EffectMath.smoke(Era.TURBINE));
        assertEquals(EffectMath.Smoke.SPARK, EffectMath.smoke(Era.AETHER));
    }
    @Test void stacksSmokeByTheShipsEras() {
        assertEquals(EffectMath.Smoke.SOOT, EffectMath.stackSmoke(Set.of(Era.STEAM, Era.AETHER)), "fed by any steam engine aboard");
        assertEquals(EffectMath.Smoke.STEAM, EffectMath.stackSmoke(Set.of(Era.TURBINE)), "turbines vent white steam");
        assertNull(EffectMath.stackSmoke(Set.of(Era.AETHER)), "aether ships do not use it");
        assertNull(EffectMath.stackSmoke(Set.of()));
    }
    @Test void flankNeedsPowerAndNoCruise() {
        assertTrue(EffectMath.flank(4, false, true)); assertFalse(EffectMath.flank(4, true, true));
        assertFalse(EffectMath.flank(4, false, false)); assertFalse(EffectMath.flank(3, false, true));
    }
    @Test void anEngineSmokesFromTheFaceOppositeItsFacing() {
        var e = EffectMath.emitters(Map.of(BlockPos.ZERO, engine(Direction.NORTH)), PARTS);
        assertEquals(1, e.exhausts().size()); assertNear(new Vec3(.5, .5, 1.05), e.exhausts().getFirst().point());
        assertEquals(Direction.SOUTH, e.exhausts().getFirst().direction());
        assertEquals(Era.STEAM, e.exhausts().getFirst().era()); assertEquals(Set.of(Era.STEAM), e.eras());
    }
    @Test void aFormedEngineCountsForTheStackButHasNoOldExhaust() {
        var e = EffectMath.emitters(Map.of(BlockPos.ZERO, Blocks.SMOKER.defaultBlockState()), PARTS);
        assertTrue(e.exhausts().isEmpty(), "formed engines smoke from their own emitter points (plan 6a)");
        assertEquals(Set.of(Era.AETHER), e.eras());
    }
    @Test void aCoveredRearExhaustPuffsFromTheTop() {
        var e = EffectMath.emitters(Map.of(BlockPos.ZERO, engine(Direction.NORTH), new BlockPos(0, 0, 1), Blocks.SPRUCE_LOG.defaultBlockState()), PARTS);
        assertEquals(1, e.exhausts().size(), "a twinhull or hauler engine behind its rudder"); assertNear(new Vec3(.5, 1.05, .5), e.exhausts().getFirst().point());
        assertEquals(Direction.UP, e.exhausts().getFirst().direction());
    }
    @Test void buriedExhaustsAndRoofedStacksStayClean() {
        BlockState planks = Blocks.OAK_PLANKS.defaultBlockState(), bricks = Blocks.BRICKS.defaultBlockState(), lantern = Blocks.LANTERN.defaultBlockState();
        var e = EffectMath.emitters(Map.of(BlockPos.ZERO, engine(Direction.NORTH), new BlockPos(0, 0, 1), planks, new BlockPos(0, 1, 0), planks,
                new BlockPos(6, 0, 0), engine(Direction.NORTH), new BlockPos(6, 0, 1), Blocks.GLASS_PANE.defaultBlockState(), new BlockPos(6, 1, 0), lantern,
                new BlockPos(3, 0, 0), bricks, new BlockPos(3, 1, 0), planks, new BlockPos(9, 0, 0), bricks, new BlockPos(9, 1, 0), lantern), PARTS);
        assertTrue(e.exhausts().isEmpty(), "covered aft and above, by planks or by a pane and a lantern");
        assertTrue(e.stackTops().isEmpty(), "a roof or a lantern caps the stack");
    }
    @Test void onlyTheTopOfAStackSmokes() {
        var e = EffectMath.emitters(Map.of(new BlockPos(3, 0, 0), Blocks.BRICKS.defaultBlockState(), new BlockPos(3, 1, 0), Blocks.BRICKS.defaultBlockState(),
                new BlockPos(3, 2, 0), Blocks.BRICKS.defaultBlockState()), PARTS);
        assertEquals(1, e.stackTops().size()); assertNear(new Vec3(3.5, 3.05, .5), e.stackTops().getFirst());
    }

    @Test void engineLoudnessFollowsOutput() {
        assertEquals(.25, EffectMath.engineVolume(0), 1e-9); assertEquals(1, EffectMath.engineVolume(1), 1e-9);
        assertEquals(.625, EffectMath.engineVolume(-.5), 1e-9, "astern is as loud"); assertEquals(1, EffectMath.engineVolume(2), 1e-9);
    }
    @Test void eachKindPlaysItsErasLayersAndOldEnginesOnlyTheBase() {
        assertEquals(List.of("engine.steam.fire"), EffectMath.layers(EngineKind.BRASS, 0));
        assertEquals(List.of("engine.steam.fire"), EffectMath.layers(EngineKind.COMPOUND, 0));
        assertEquals(List.of("engine.turbine.run_medium"), EffectMath.layers(EngineKind.TURBINE, 0));
        assertEquals(List.of("engine.aether.hum"), EffectMath.layers(EngineKind.AETHER, 0));
        assertEquals(List.of("engine.steam.fire"), EffectMath.layers(EngineKind.STEAM_SMALL, 1));
        assertEquals(List.of("engine.steam.fire", "engine.steam.governor"), EffectMath.layers(EngineKind.STEAM_MEDIUM, 2));
        assertEquals(List.of("engine.turbine.run_medium", "engine.turbine.oil_burner"), EffectMath.layers(EngineKind.OIL_TURBINE, 1));
        assertEquals(List.of("engine.turbine.run_large", "engine.turbine.oil_burner", "engine.turbine.lp_whine"), EffectMath.layers(EngineKind.OIL_TURBINE, 2));
        assertEquals(List.of("engine.aether.hum"), EffectMath.layers(EngineKind.AETHER_DRIVE, 1));
        for (EngineKind kind : EngineKind.values()) for (int formed = 0; formed <= 2; formed++)
            assertTrue(EffectMath.layers(kind, formed).size() <= 3, kind + " " + formed);
    }
    @Test void layersFollowTheEngine() {
        assertEquals(.85, EffectMath.layerPitch("engine.turbine.run_large", 0), 1e-9);
        assertEquals(1.15, EffectMath.layerPitch("engine.aether.hum", 1), 1e-9);
        assertEquals(1.15, EffectMath.layerPitch("engine.turbine.lp_whine", -2), 1e-9, "astern and overdrive clamp to full");
        assertEquals(1, EffectMath.layerPitch("engine.steam.fire", 1), 1e-9, "the fire crackles at its own speed");
        assertEquals(1, EffectMath.layerPitch("engine.turbine.oil_burner", .5), 1e-9);
        assertFalse(EffectMath.pitched("engine.steam.governor"));
    }
    @Test void windIsSilentBelowTwoBlocksASecondAndFullAtTwelve() {
        assertEquals(0, EffectMath.windVolume(1.9), 1e-9); assertEquals(Math.pow(.5, 1.5), EffectMath.windVolume(6), 1e-9);
        assertEquals(1, EffectMath.windVolume(12), 1e-9); assertEquals(1, EffectMath.windVolume(20), 1e-9);
        assertEquals(.8, EffectMath.windPitch(0), 1e-9); assertEquals(1.2, EffectMath.windPitch(12), 1e-9);
    }
    @Test void onlyTheSixNearestBurningEnginesWithinFortyEightBlocksAreHeard() {
        List<Double> engines = new ArrayList<>(List.of(49., 5., 40., 10., 35., 15., 30., 20., 25., 47.));
        assertEquals(List.of(5., 10., 15., 20., 25., 30.), EffectMath.loudest(engines, d -> d, d -> true));
        assertEquals(List.of(), EffectMath.loudest(List.of(48.5, 60.), d -> d, d -> true));
        assertEquals(List.of(10.), EffectMath.loudest(List.of(5., 10.), d -> { assertTrue(d > 6, "distance asked of an unheard engine"); return d; }, d -> d > 6), "a parked engine is quiet");
    }
    @Test void aSeventhEngineWaitsForASlotAndAFadingEngineKeepsItsSlot() {
        var plan = EffectMath.loopPlan(List.of(1, 2, 3, 4, 5, 7), Set.of(1, 2, 3, 4, 5, 6));
        assertEquals(List.of(1, 2, 3, 4, 5), plan.play(), "the seventh waits while the fading sixth holds its slot");
        assertEquals(List.of(6), plan.fade());
        plan = EffectMath.loopPlan(List.of(1, 2, 3, 4, 5, 7), Set.of(1, 2, 3, 4, 5));
        assertEquals(List.of(1, 2, 3, 4, 5, 7), plan.play(), "it starts once the fade ends");
        assertEquals(List.of(), plan.fade());
        plan = EffectMath.loopPlan(List.of(6, 1), Set.of(1, 6));
        assertEquals(List.of(6, 1), plan.play(), "a fading engine heard again resumes in its own slot");
        assertEquals(List.of(1, 2, 3, 4, 5, 6), EffectMath.loopPlan(List.of(1, 2, 3, 4, 5, 6, 7, 8), Set.of()).play(), "nearest first, six at most");
        plan = EffectMath.loopPlan(List.of(9), Set.of(1, 2, 3, 4, 5, 6));
        assertEquals(List.of(), plan.play(), "six fading engines leave no slot");
        assertEquals(Set.of(1, 2, 3, 4, 5, 6), Set.copyOf(plan.fade()));
    }
    @Test void onlyABurningAetherDriveChimesAndRarely() {
        assertTrue(EffectMath.chimes(EngineKind.AETHER_DRIVE, true, 0));
        assertFalse(EffectMath.chimes(EngineKind.AETHER_DRIVE, true, EffectMath.CHIME_CHANCE));
        assertFalse(EffectMath.chimes(EngineKind.AETHER_DRIVE, false, 0), "a dry drive is silent");
        assertFalse(EffectMath.chimes(EngineKind.AETHER, true, 0), "the old Aether Drive has the hum only (C45)");
    }
    @Test void aLoopFadesOutAfterItsEngineStopsBurning() {
        assertEquals(1, EffectMath.loopFade(0), 1e-9); assertEquals(.5, EffectMath.loopFade(5), 1e-9);
        assertEquals(0, EffectMath.loopFade(10), 1e-9); assertEquals(0, EffectMath.loopFade(30), 1e-9);
    }
    @Test void glowFollowsPower() {
        assertEquals(0, EffectMath.glowLevel(false, 1), 1e-9); assertEquals(.2, EffectMath.glowLevel(true, 0), 1e-9);
        assertEquals(.6, EffectMath.glowLevel(true, .5), 1e-9); assertEquals(1, EffectMath.glowLevel(true, -1), 1e-9);
    }
    @Test void hopsCountFromTheNearestEngineAndStopAtTheCap() {
        Set<BlockPos> line = new HashSet<>(); for (int x = 1; x <= 300; x++) line.add(new BlockPos(x, 0, 0));
        Map<BlockPos, Integer> hops = EffectMath.hops(line, Set.of(BlockPos.ZERO), EffectMath.MAX_GLOWING);
        assertEquals(0, hops.get(new BlockPos(1, 0, 0))); assertEquals(9, hops.get(new BlockPos(10, 0, 0)));
        assertEquals(128, hops.size()); assertFalse(hops.containsKey(new BlockPos(200, 0, 0)));
        assertTrue(EffectMath.hops(Set.of(new BlockPos(5, 5, 5)), Set.of(BlockPos.ZERO), 128).isEmpty(), "a conduit joined to no engine stays dark");
    }
    @Test void thePulseTravelsOutward() {
        double crestAtHopOne = 20 * (1.0 / EffectMath.PULSE_SPACING) / EffectMath.PULSE_HZ;
        assertEquals(1, EffectMath.conduitGlow(true, 1, 0, 0), 1e-9);
        assertEquals(1, EffectMath.conduitGlow(true, 1, 1, crestAtHopOne), 1e-9);
        assertTrue(EffectMath.conduitGlow(true, 1, 3, 0) < EffectMath.conduitGlow(true, 1, 0, 0));
        assertEquals(0, EffectMath.conduitGlow(false, 1, 0, 0), 1e-9);
    }
    @Test void theConduitTintIsTheEngineColourDimmedToTheGlowWithAFloor() {
        int violet = EffectMath.kindColour(EngineKind.AETHER); // 0xB36BFF
        assertEquals(violet, EffectMath.conduitTint(violet, 1), "the crest is the engine's colour");
        assertEquals(0x8F56CC, EffectMath.conduitTint(violet, .8), "a brighter glow is that share of the colour, rounded per channel");
        assertEquals(0x6B4099, EffectMath.conduitTint(violet, .6), "the floor");
        assertEquals(0x6B4099, EffectMath.conduitTint(violet, .08), "a dimmer glow stays at the floor, never near black");
        assertEquals(EffectMath.conduitTint(violet, .6), EffectMath.conduitTint(violet, 0), "zero glow is the floor too");
        assertEquals(violet, EffectMath.conduitTint(violet, 2), "the glow is capped at full");
        int amber = EffectMath.kindColour(EngineKind.BRASS);
        // Full output, at the pulse's trough (0.4 glow): held at the 60 % floor, not a blend toward another hue.
        assertEquals(0x8B6423, EffectMath.conduitTint(amber, EffectMath.conduitGlow(true, 1, 0, 20.0 / 3)), "the trough is the engine's colour, dimmed");
    }
    @Test void pennantStretchesAndFluttersWithSpeed() {
        assertEquals(.4, EffectMath.pennantLength(0), 1e-9); assertEquals(.7, EffectMath.pennantLength(4), 1e-9);
        assertEquals(1, EffectMath.pennantLength(8), 1e-9); assertEquals(1, EffectMath.pennantLength(20), 1e-9);
        assertEquals(1, EffectMath.flutterHz(0), 1e-9); assertEquals(3.5, EffectMath.flutterHz(6), 1e-9); assertEquals(6, EffectMath.flutterHz(12), 1e-9);
    }
    @Test void pennantStreamsAgainstTheAirflowAndRestsAlongItsFacing() {
        assertTrue(EffectMath.pennantPoints(Direction.NORTH, new Vec3(.4, 0, 0), 8, 0).getLast().x < -.5, "flying east, it streams west");
        assertTrue(EffectMath.pennantPoints(Direction.SOUTH, Vec3.ZERO, 0, 0).getLast().z > .5, "at rest it trails along FACING");
        assertNear(EffectMath.PENNANT_FINIAL, EffectMath.pennantPoints(Direction.EAST, Vec3.ZERO, 0, 7).getFirst());
        assertEquals(EffectMath.PENNANT_SEGMENTS + 1, EffectMath.pennantPoints(Direction.EAST, Vec3.ZERO, 0, 0).size(), "the finial and one joint per segment");
    }
    @Test void theTrailSwingsFromFacingToAgainstTheAirflowAcrossABand() {
        double south = 0, west = Math.atan2(-1, 0);
        assertEquals(south, EffectMath.trailYaw(Direction.SOUTH, Vec3.ZERO), 1e-9, "still air trails along FACING");
        assertEquals(south, EffectMath.trailYaw(Direction.SOUTH, new Vec3(EffectMath.STILL_AIR, 0, 0)), 1e-9, "up to the band it still trails along FACING");
        assertEquals(west, EffectMath.trailYaw(Direction.SOUTH, new Vec3(EffectMath.FULL_AIR, 0, 0)), 1e-9, "from the band's top it streams against the airflow");
        double mid = (EffectMath.STILL_AIR + EffectMath.FULL_AIR) / 2;
        assertEquals((south + west) / 2, EffectMath.trailYaw(Direction.SOUTH, new Vec3(mid, 0, 0)), 1e-9, "halfway it is halfway round");
        double north = Math.PI, eastward = Math.atan2(1, 0);
        double yaw = EffectMath.trailYaw(Direction.NORTH, new Vec3(-mid, 0, 0));
        assertEquals(0, Math.IEEEremainder(yaw - (north + eastward) / 2, 2 * Math.PI), 1e-9, "it turns the short way round, across the ±180° seam");
    }
    @Test void theTipMovesLittleAsTheAirflowCrossesTheBand() {
        Fuzz.check("trail is continuous in airflow", 2000, (r, log) -> {
            Direction facing = Fuzz.pick(r, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);
            double angle = r.nextDouble() * 2 * Math.PI, speed = r.nextDouble() * 4, cycles = r.nextDouble() * 100;
            double at = EffectMath.STILL_AIR - .01 + r.nextDouble() * (EffectMath.FULL_AIR - EffectMath.STILL_AIR + .02);
            log.append(facing).append(' ').append(angle).append(' ').append(at);
            Vec3 a = new Vec3(Math.sin(angle) * at, 0, Math.cos(angle) * at), b = a.scale((at + .001) / at);
            assertTrue(EffectMath.pennantPoints(facing, a, speed, cycles).getLast().distanceTo(EffectMath.pennantPoints(facing, b, speed, cycles).getLast()) < .05);
        });
    }
    @Test void flutterPhaseIsContinuousInSpeed() {
        Vec3 airflow = new Vec3(.3, 0, 0);
        assertTrue(EffectMath.pennantPoints(Direction.NORTH, airflow, 6, .3).getLast().distanceTo(EffectMath.pennantPoints(Direction.NORTH, airflow, 6.1, .3).getLast()) < .05,
                "a small change of speed at the same phase moves the tip a little");
    }
    @Test void pennantNeverReachesMoreThanOneBlockBeyondItsCell() {
        Fuzz.check("pennant stays within one block", 5000, (r, log) -> {
            Direction facing = Fuzz.pick(r, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);
            Vec3 airflow = new Vec3(r.nextGaussian() * .4, r.nextGaussian() * .1, r.nextGaussian() * .4);
            double speed = r.nextDouble() * 20, cycles = r.nextDouble() * 10_000;
            log.append(facing).append(' ').append(airflow).append(' ').append(speed).append(' ').append(cycles);
            for (Vec3 p : EffectMath.pennantPoints(facing, airflow, speed, cycles))
                assertTrue(p.x >= -1 && p.x <= 2 && p.y >= -1 && p.y <= 2 && p.z >= -1 && p.z <= 2, p.toString());
        });
    }

    /** A deck at y 0 with an opening at the origin, a funnel round it from y 1 to y {@code top}, and whatever else {@code extra} names. */
    private static java.util.function.Predicate<BlockPos> funnel(int top, Set<BlockPos> extra) {
        return p -> extra.contains(p) || p.equals(BlockPos.ZERO) ? extra.contains(p)
                : p.getY() == 0 ? Math.abs(p.getX()) <= 3 && Math.abs(p.getZ()) <= 3
                : p.getY() >= 1 && p.getY() <= top && Math.max(Math.abs(p.getX()), Math.abs(p.getZ())) == 1;
    }

    @Test void smokeRisesUpItsUptakeToTheFunnelMouth() {
        // From under the deck (y -4, open engine room below the deck) and from the opening itself, the smoke shows at the mouth, y 7.
        assertEquals(7, EffectMath.uptakeRise(funnel(6, Set.of()), BlockPos.ZERO));
        assertEquals(11, EffectMath.uptakeRise(funnel(6, Set.of()), new BlockPos(0, -4, 0)));
        // A flush opening in a bare deck: just over the deck.
        assertEquals(1, EffectMath.uptakeRise(funnel(0, Set.of()), BlockPos.ZERO));
        // Out in the open, or with its own cell taken, it stays where it is.
        assertEquals(0, EffectMath.uptakeRise(p -> false, BlockPos.ZERO));
        assertEquals(0, EffectMath.uptakeRise(funnel(6, Set.of(BlockPos.ZERO)), BlockPos.ZERO));
        // A capped shaft: never past the last open cell under the cap.
        assertEquals(3, EffectMath.uptakeRise(funnel(6, Set.of(new BlockPos(0, 4, 0))), BlockPos.ZERO));
    }
}
