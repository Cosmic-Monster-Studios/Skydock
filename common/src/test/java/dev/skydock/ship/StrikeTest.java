package dev.skydock.ship;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import static org.junit.jupiter.api.Assertions.*;

class StrikeTest {
    // Before the block-state constants below, which need the registries.
    static { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    private static final BlockState PLANK = Blocks.OAK_PLANKS.defaultBlockState(), IRON = Blocks.IRON_BLOCK.defaultBlockState(),
            ARMOUR = Blocks.NETHERITE_BLOCK.defaultBlockState(), HELM = Blocks.LECTERN.defaultBlockState();
    private static final ToDoubleFunction<BlockState> HARDNESS = s -> ShipDamage.strikeHardness(s, h -> h.is(Blocks.LECTERN));
    private static final BlockPos HIT = new BlockPos(2, 2, 0); // bow face of a 5×5×5 hull, shot travelling +Z into it
    private static Map<BlockPos, BlockState> cube() {
        Map<BlockPos, BlockState> hull = new LinkedHashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.ZERO, new BlockPos(4, 4, 4))) hull.put(p.immutable(), PLANK);
        return hull;
    }
    private static List<BlockPos> strike(Map<BlockPos, BlockState> hull, BlockPos hit, int budget) { return strike(hull, hit, budget, 6); }
    private static List<BlockPos> strike(Map<BlockPos, BlockState> hull, BlockPos hit, int budget, double damage) {
        return ShipDamage.strikeCells(hull, hit, new Vec3(0, 0, 1), 1.5, budget, damage, HARDNESS, s -> s.is(Blocks.NETHERITE_BLOCK));
    }

    @Test void aShotBreaksThreeCellsNearestFirstAndDeeperOnTies() {
        assertEquals(List.of(HIT, new BlockPos(2, 2, 1), new BlockPos(2, 1, 0)), strike(cube(), HIT, 3));
    }
    @Test void theStrikeStaysWithinOneAndAHalfBlocks() {
        List<BlockPos> all = strike(cube(), new BlockPos(2, 2, 2), 100, 1000);
        assertEquals(19, all.size(), "the hit cell, six face and twelve edge neighbours");
        assertFalse(all.contains(new BlockPos(3, 3, 3)), "a corner neighbour is 1.73 away");
    }
    @Test void penetrationStopsAtAHarderBlock() {
        Map<BlockPos, BlockState> hull = cube(); hull.put(new BlockPos(2, 2, 1), IRON);
        assertEquals(List.of(HIT), strike(hull, HIT, 3), "iron (5) behind the hit ends the walk");
        hull.put(HIT, IRON);
        assertEquals(List.of(HIT), strike(hull, HIT, 3), "the cannon's 6 points pay for an iron hit cell and nothing after it");
        assertEquals(List.of(), strike(hull, HIT, 3, 4), "a weaker weapon leaves it whole");
    }
    @Test void aShotSpendsItsDamageCellByCell() {
        assertEquals(1, strike(cube(), HIT, 3, 2).size(), "2 points pay for one plank");
        assertEquals(1, strike(cube(), HIT, 3, 3.9).size());
        assertEquals(2, strike(cube(), HIT, 3, 4).size());
        assertEquals(0, strike(cube(), HIT, 3, 1.9).size(), "a shot too weak for the hit cell breaks nothing");
        assertEquals(8, strike(cube(), HIT, 8, 1000).size(), "a heavy gun is still held to its cell count");
        Map<BlockPos, BlockState> canvas = cube(); canvas.replaceAll((p, s) -> Blocks.OAK_LEAVES.defaultBlockState());
        assertEquals(3, strike(canvas, HIT, 3, .75).size(), "a soft cell costs its hardness, never under a quarter point");
    }
    @Test void anUnbreakableBlockShieldsWhatLiesBehindIt() {
        Map<BlockPos, BlockState> hull = cube(); hull.put(new BlockPos(2, 2, 1), Blocks.BEDROCK.defaultBlockState());
        assertEquals(List.of(HIT), strike(hull, HIT, 3), "bedrock behind the hit ends the walk like any harder block");
        hull.put(HIT, Blocks.BARRIER.defaultBlockState());
        assertEquals(List.of(), strike(hull, HIT, 3), "an unbreakable hit cell breaks nothing");
    }
    @Test void anNpcHullsLootChestIsPassedOverLikeTheHelm() {
        Map<BlockPos, BlockState> hull = cube(); hull.put(HIT, Blocks.CHEST.defaultBlockState());
        ToDoubleFunction<BlockState> npc = s -> ShipDamage.strikeHardness(s, ShipDamage.spared(ShipKind.PIRATE, h -> h.is(Blocks.LECTERN)));
        List<BlockPos> cells = ShipDamage.strikeCells(hull, HIT, new Vec3(0, 0, 1), 1.5, 3, 6, npc, s -> false);
        assertFalse(cells.contains(HIT), "the loot chest stays"); assertEquals(3, cells.size(), "the shot takes the cells round it instead");
        ToDoubleFunction<BlockState> player = s -> ShipDamage.strikeHardness(s, ShipDamage.spared(ShipKind.PLAYER, h -> h.is(Blocks.LECTERN)));
        assertTrue(ShipDamage.strikeCells(hull, HIT, new Vec3(0, 0, 1), 1.5, 3, 6, player, s -> false).contains(HIT), "a player's chest breaks as before");
        assertTrue(ShipDamage.spared(ShipKind.PIRATE, h -> h.is(Blocks.LECTERN)).test(HELM), "the helm stays on both");
        assertFalse(ShipDamage.spared(ShipKind.PIRATE, h -> h.is(Blocks.LECTERN)).test(Blocks.BARREL.defaultBlockState()), "a barrel is no loot chest");
    }
    @Test void armourAbsorbsTheShotAndIsLast() {
        Map<BlockPos, BlockState> hull = cube(); hull.put(HIT, ARMOUR);
        assertEquals(List.of(HIT), strike(hull, HIT, 3));
        hull.put(HIT, PLANK); hull.put(new BlockPos(2, 2, 1), ARMOUR);
        assertEquals(List.of(HIT, new BlockPos(2, 2, 1)), strike(hull, HIT, 3), "the plate behind takes the dent and shields the rest");
    }
    @Test void theHelmNeverBreaksButDoesNotShieldItsNeighbours() {
        Map<BlockPos, BlockState> hull = cube(); hull.put(HIT, HELM);
        assertEquals(List.of(new BlockPos(2, 2, 1), new BlockPos(2, 1, 0), new BlockPos(1, 2, 0)), strike(hull, HIT, 3));
    }
    @Test void playerHullsUseTheSpecRules() {
        assertEquals(new ShipDamage.StrikeRules(6, 3, 1.5, 1, true, false), ShipDamage.strikeRules(new Ship()));
    }
    private static Ship pirate() {
        Ship ship = new Ship(); ship.kind = ShipKind.PIRATE; ship.tier = dev.skydock.data.DockTier.BRIG;
        ship.dock = new BlockPos(5000, 120, 0); ship.yard = ShipSavedData.yardOf(3);
        ship.pose = new ShipPose(5000, 120, 0, 0); ship.previousPose = ship.pose;
        ship.blocks.put(BlockPos.ZERO, PLANK);
        return ship;
    }
    private static Ship playerShip() { Ship ship = pirate(); ship.kind = ShipKind.PLAYER; return ship; }
    @Test void pirateHullsAlwaysTakeStrikesAndDropNothing() {
        assertEquals(new ShipDamage.StrikeRules(6, 3, 1.5, 1, false, true), ShipDamage.strikeRules(pirate()));
        assertEquals(new ShipDamage.StrikeRules(6, 3, 1.5, 1, true, false), ShipDamage.strikeRules(playerShip()), "unchanged for players");
    }
    @Test void aHeavierWeaponStrikesByItsOwnRules() {
        dev.skydock.data.WeaponRules heavy = new dev.skydock.data.WeaponRules(40, 2.5, 12, 2, 20);
        assertEquals(new ShipDamage.StrikeRules(40, 12, 2.5, 2, true, false), ShipDamage.strikeRules(playerShip(), heavy));
        assertEquals(new ShipDamage.StrikeRules(40, 12, 2.5, 2, false, true), ShipDamage.strikeRules(pirate(), heavy));
    }
    @Test void aShipThatCannotBeEditedIsNeverStruck() {
        // The gate comes first, so neither the server nor the world is read.
        Ship moving = new Ship(); moving.phase = "launching";
        assertEquals(0, ShipDamage.strike(null, null, moving, HIT, new Vec3(0, 0, 1), ShipDamage.strikeRules(moving)));
        Ship lost = new Ship(); lost.yardLost = true;
        assertEquals(0, ShipDamage.strike(null, null, lost, HIT, new Vec3(0, 0, 1), new ShipDamage.StrikeRules(6, 3, 1.5, 1, true, true)));
    }
    @Test void struckShipsAreRefreshedOncePerTick() throws IOException {
        ShipDamage.clear();
        Ship a = new Ship(), b = new Ship();
        ShipDamage.struckThisTick(a); ShipDamage.struckThisTick(b); ShipDamage.struckThisTick(a);
        assertEquals(List.of(a, b), ShipDamage.drainStruck(), "each struck ship once, however many shots landed");
        assertEquals(List.of(), ShipDamage.drainStruck(), "and the next tick starts empty");
        String strike = body(Files.readString(Path.of("src/main/java/dev/skydock/ship/ShipDamage.java")), "public static int strike(");
        for (String perHit : List.of("ShipManager.refresh(", "syncPlayers(", "syncHulls(", "ShipEdits.setState("))
            assertFalse(strike.contains(perHit), "a hit leaves the refresh and sync to the batched pass: " + perHit);
        assertTrue(Files.readString(Path.of("src/main/java/dev/skydock/ship/ShipManager.java")).contains("ShipDamage.drainStruck()"), "the server tick refreshes struck ships");
    }
    @Test void aStrikeIsNotACollision() throws IOException {
        String source = Files.readString(Path.of("src/main/java/dev/skydock/ship/ShipDamage.java"));
        for (String method : List.of("public static int strike(", "private static void breakCell(")) {
            String body = body(source, method);
            for (String flight : List.of("cruise", "telegraph", "holdAltitude", "headingLock", "autopilot", "Autopilot", "blocked", ".velocity", "impact("))
                assertFalse(body.contains(flight), method + " leaves flight state alone: " + flight);
        }
    }

    /** The text from {@code signature} to the brace closing the first {@code {} after it. */
    private static String body(String source, String signature) {
        int start = source.indexOf(signature);
        assertTrue(start >= 0, "missing " + signature);
        int open = source.indexOf('{', start), depth = 0;
        for (int i = open; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '{') depth++;
            else if (c == '}' && --depth == 0) return source.substring(start, i + 1);
        }
        return fail("unclosed " + signature);
    }
}
