package dev.skydock.ship;

import dev.skydock.data.CollisionRules;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

import static org.junit.jupiter.api.Assertions.*;

class ShipDamageTest {
    // Before the block-state constant below, which needs the registries.
    static { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    private static final CollisionRules RULES = CollisionRules.DEFAULT;
    private static final BlockState PLANK = Blocks.OAK_PLANKS.defaultBlockState();

    @Test void impactsAtOrBelowTheSafeSpeedBreakNothing() {
        assertEquals(0, ShipDamage.energy(50_000, 0));
        assertEquals(0, ShipDamage.energy(50_000, -1.4));
        assertEquals(0, ShipDamage.energy(0, 9));
        assertFalse(ShipDamage.breaks(RULES, 0, 0));
    }

    @Test void impactEnergyGoesByMassAndTheSquareOfTheSpeed() {
        assertEquals(62_500, ShipDamage.energy(5_000, 5));
        assertEquals(4 * ShipDamage.energy(5_000, 3), ShipDamage.energy(5_000, 6), "twice the speed, four times the energy");
        assertEquals(9 * ShipDamage.energy(5_000, 6), ShipDamage.energy(45_000, 6), "nine times the mass, nine times the energy");
        assertEquals(15.625, ShipDamage.points(RULES, ShipDamage.energy(5_000, 5)), "4,000 joules break one point of toughness");
    }

    @Test void aGentleBumpBreaksNothingAndAFastCrashWrecksTheBow() {
        // A 5-tonne scout, a wall of planks 9 wide, 9 high and 12 deep, flying +Z nose-first into one touching cell.
        Map<BlockPos, BlockState> hull = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(8, 8, 11))) hull.put(p.immutable(), PLANK);
        List<BlockPos> nose = List.of(new BlockPos(4, 4, 11));
        assertEquals(0, crash(hull, nose, 5_000, 4).size(), "1 b/s over the safe speed cannot pay for a plank");
        int cruising = crash(hull, nose, 5_000, 8).size(), flatOut = crash(hull, nose, 5_000, 12).size();
        assertEquals(7, cruising, "15.6 points of toughness at 2 a plank");
        assertEquals(25, flatOut);
        assertEquals(RULES.maxBlocks(), crash(hull, nose, 250_000, 12).size(), "a dreadnought's crash is held to the cap");
    }
    private static List<BlockPos> crash(Map<BlockPos, BlockState> hull, List<BlockPos> contacts, double mass, double speed) {
        double excess = speed - RULES.minSpeed();
        return ShipDamage.crumple(hull, contacts, new Vec3(0, 0, 1), ShipDamage.points(RULES, ShipDamage.energy(mass, excess)), RULES.maxBlocks(),
                ShipDamage.crashCost(s -> s.is(Blocks.LECTERN), s -> s.is(Blocks.NETHERITE_BLOCK)));
    }

    @Test void theCrushWorksInwardFromTheContactBeforeItSpreads() {
        Map<BlockPos, BlockState> hull = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(4, 4, 4))) hull.put(p.immutable(), PLANK);
        BlockPos nose = new BlockPos(2, 2, 4);
        List<BlockPos> cells = ShipDamage.crumple(hull, List.of(nose), new Vec3(0, 0, 1), 100, 4, s -> 2);
        assertEquals(List.of(nose, new BlockPos(2, 2, 3), new BlockPos(2, 2, 2), new BlockPos(2, 1, 4)), cells,
                "two steps inward come before the first step sideways");
        assertEquals(List.of(nose), ShipDamage.crumple(hull, List.of(nose), new Vec3(0, 0, 1), 3.9, 100, s -> 2), "the points run out");
        assertEquals(List.of(), ShipDamage.crumple(hull, List.of(nose), new Vec3(0, 0, 1), 0, 100, s -> 2));
        assertEquals(List.of(), ShipDamage.crumple(hull, List.of(nose), new Vec3(0, 0, 1), 100, 0, s -> 2));
        assertEquals(125, ShipDamage.crumple(hull, List.of(nose), new Vec3(0, 0, 1), 1e9, 4096, s -> 2).size(), "enough energy takes the whole hull, each cell once");
    }

    @Test void aCellTooHardShieldsWhatIsBehindItAndTheHelmDoesNot() {
        // A one-wide keel running back from the nose: nothing can go round.
        Map<BlockPos, BlockState> keel = new HashMap<>();
        for (int z = 0; z <= 4; z++) keel.put(new BlockPos(0, 0, z), PLANK);
        List<BlockPos> nose = List.of(new BlockPos(0, 0, 4));
        ToDoubleFunction<BlockState> cost = ShipDamage.crashCost(s -> s.is(Blocks.LECTERN), s -> s.is(Blocks.NETHERITE_BLOCK));
        assertEquals(5, ShipDamage.crumple(keel, nose, new Vec3(0, 0, 1), 100, 100, cost).size());
        keel.put(new BlockPos(0, 0, 2), Blocks.OBSIDIAN.defaultBlockState());
        assertEquals(List.of(new BlockPos(0, 0, 4), new BlockPos(0, 0, 3)), ShipDamage.crumple(keel, nose, new Vec3(0, 0, 1), 40, 100, cost), "obsidian holds against a blow that cannot pay for it");
        assertEquals(5, ShipDamage.crumple(keel, nose, new Vec3(0, 0, 1), 100, 100, cost).size(), "and gives way to one that can");
        keel.put(new BlockPos(0, 0, 2), Blocks.LECTERN.defaultBlockState());
        List<BlockPos> pastHelm = ShipDamage.crumple(keel, nose, new Vec3(0, 0, 1), 100, 100, cost);
        assertEquals(4, pastHelm.size(), "the crush passes the helm"); assertFalse(pastHelm.contains(new BlockPos(0, 0, 2)), "and leaves it");
        keel.put(new BlockPos(0, 0, 2), Blocks.BEDROCK.defaultBlockState());
        assertEquals(2, ShipDamage.crumple(keel, nose, new Vec3(0, 0, 1), 1e12, 100, cost).size(), "an unbreakable block has no price");
    }

    @Test void armourCostsACrashFourTimesItsHardness() {
        assertEquals(2, ShipDamage.toughness(2, false));
        assertEquals(24, ShipDamage.toughness(6, true));
        assertEquals(ShipDamage.MIN_TOUGHNESS, ShipDamage.toughness(0, false), "leaves and glass still cost something");
        assertEquals(Double.POSITIVE_INFINITY, ShipDamage.toughness(-1, true));
    }

    @Test void twoShipsThatMeetShareTheBlowEqually() {
        assertEquals(ShipDamage.ramEnergy(5_000, 250_000, 6), ShipDamage.ramEnergy(250_000, 5_000, 6), "whoever rams, each hull takes the same");
        assertEquals(.25 * ShipDamage.energy(5_000, 6), ShipDamage.ramEnergy(5_000, 5_000, 6), 1e-6, "equal ships: half the reduced-mass energy each");
        assertTrue(ShipDamage.ramEnergy(5_000, 250_000, 6) < .5 * ShipDamage.energy(5_000, 6), "never more than the lighter ship carried");
        assertEquals(0, ShipDamage.ramEnergy(5_000, 5_000, 0));
        assertEquals(0, ShipDamage.ramEnergy(0, 5_000, 6));
    }

    @Test void onlySoftTerrainWithNothingInItIsBroken() {
        assertTrue(ShipDamage.ploughable(RULES, 5, .2f, false), "leaves");
        assertTrue(ShipDamage.ploughable(RULES, 5, 2, false), "planks at 8 b/s");
        assertFalse(ShipDamage.ploughable(RULES, 2, 2, false), "planks hold at 5 b/s, as a hull's do");
        assertFalse(ShipDamage.ploughable(RULES, 50, 3, false), "ore and anything harder stops the ship");
        assertFalse(ShipDamage.ploughable(RULES, 50, 2.5f, true), "a chest is never broken");
        assertFalse(ShipDamage.ploughable(RULES, 50, -1, false), "nor bedrock");
        assertFalse(ShipDamage.ploughable(RULES, 0, 0, false), "nor anything at the safe speed");
    }

    @Test void ploughingThroughTerrainCostsSpeedOverTheSafeLimit() {
        assertEquals(1, ShipDamage.ploughScale(9, 3, 0, 100));
        assertEquals(3.0 / 9, ShipDamage.ploughScale(9, 3, 100, 100), 1e-9, "all the energy spent leaves the safe speed");
        assertEquals((3 + 6 * Math.sqrt(.75)) / 9, ShipDamage.ploughScale(9, 3, 25, 100), 1e-9);
        assertEquals(3.0 / 9, ShipDamage.ploughScale(9, 3, 500, 100), 1e-9, "never below the safe speed, never backwards");
        assertEquals(1, ShipDamage.ploughScale(2, 3, 5, 100));
        assertEquals(1, ShipDamage.ploughScale(9, 3, 5, 0));
    }

    @Test void aSlowHeavyHullGrindsThroughIronThatSpeedAloneWouldNotBreak() {
        // A one-wide iron ram, 1.5 b/s over the safe speed: far under the 7.5 iron's hardness would ask of terrain.
        Map<BlockPos, BlockState> ram = new HashMap<>();
        for (int z = 0; z <= 3; z++) ram.put(new BlockPos(0, 0, z), Blocks.IRON_BLOCK.defaultBlockState());
        List<BlockPos> nose = List.of(new BlockPos(0, 0, 3));
        assertEquals(0, crash(ram, nose, 5_000, 4.5).size(), "a scout's nudge cannot pay for iron");
        assertEquals(2, crash(ram, nose, 50_000, 4.5).size(), "a dreadnought's at the same speed can: 14 points, iron at 5");
        assertFalse(ShipDamage.breaks(RULES, 1.5, 5), "terrain still asks for speed");
    }

    @Test void creaturesTakeMoreFromAHeavierHullAtTheSameSpeed() {
        assertEquals(5, ShipDamage.creatureDamage(RULES, RULES.entityMass(), 5), 1e-9, "the reference hull strikes at the rules' rate");
        assertEquals(10, ShipDamage.creatureDamage(RULES, 4 * RULES.entityMass(), 5), 1e-9, "four times the mass, twice the harm");
        assertEquals(2.5, ShipDamage.creatureDamage(RULES, 1, 5), 1e-9, "never under half");
        assertEquals(20, ShipDamage.creatureDamage(RULES, 1e9, 5), 1e-9, "never over four times");
        assertEquals(0, ShipDamage.creatureDamage(RULES, 50_000, 0));
        assertEquals(0, ShipDamage.creatureDamage(RULES, 0, 5));
    }

    @Test void harderBlocksNeedAFasterImpact() {
        // Terrain only. Canvas lift cells (1) give way before planks (2), and those before engines (4).
        assertTrue(ShipDamage.breaks(RULES, 1.5, 1));
        assertFalse(ShipDamage.breaks(RULES, 1.5, 2));
        assertTrue(ShipDamage.breaks(RULES, 3, 2));
        assertFalse(ShipDamage.breaks(RULES, 5.9, 4));
        assertFalse(ShipDamage.breaks(RULES, 1000, -1));
    }
    @Test void aFreighterRunningAsternAtTheTelegraphBreaksItsSternEngines() {
        // 9.6 b/s is 6.6 over the safe speed: enough for engines (hardness 4), and a budget well above the two that lead astern.
        double excess = 9.6 - RULES.minSpeed();
        assertTrue(ShipDamage.breaks(RULES, excess, 4));
        assertTrue(ShipDamage.points(RULES, ShipDamage.energy(2700, excess)) >= 2 * ShipDamage.toughness(4, false));
    }

    @Test void theBreachIsToldToThePilotOrElseTheOwner() {
        Ship ship = new Ship(); ship.owner = java.util.UUID.randomUUID();
        assertEquals(ship.owner, ShipPhysics.flyer(ship), "a released helm with the telegraph rung still has someone to tell");
        ship.pilot = java.util.UUID.randomUUID();
        assertEquals(ship.pilot, ShipPhysics.flyer(ship));
    }
}
