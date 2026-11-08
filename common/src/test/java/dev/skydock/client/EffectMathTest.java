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
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

/** Smoke rates, colours and where engines and smokestacks may puff from. */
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
}
