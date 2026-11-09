package dev.skydock.ship;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class HullWatchTest {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        UNLIT = Blocks.REDSTONE_LAMP.defaultBlockState(); LIT = UNLIT.setValue(BlockStateProperties.LIT, true);
    }

    private static BlockState LIT, UNLIT;
    private static final BlockPos LAMP = new BlockPos(1, 2, 3);

    private static Ship ship(int region) {
        Ship ship = new Ship(); ship.yard = ShipSavedData.yardOf(region);
        ship.blocks.put(LAMP, LIT); ship.blocks.put(BlockPos.ZERO, Blocks.OAK_PLANKS.defaultBlockState());
        return ship;
    }

    @Test void aLampTurningOffAfterTheUseReachesTheHullOnTheNextTick() {
        Ship ship = ship(3); HullWatch watch = new HullWatch(); Map<BlockPos, BlockState> yard = new HashMap<>();
        yard.put(ship.yard.offset(LAMP), UNLIT);
        watch.changed(ship.yard.offset(LAMP));
        assertEquals(List.of(ship), watch.apply(List.of(ship), yard::get, 0));
        assertEquals(UNLIT, ship.blocks.get(LAMP)); assertEquals(1, ship.revision);
    }

    @Test void manyChangesToOneShipInATickMoveItsRevisionOnce() {
        Ship ship = ship(3); HullWatch watch = new HullWatch(); Map<BlockPos, BlockState> yard = new HashMap<>();
        BlockPos lever = new BlockPos(1, 3, 3);
        ship.blocks.put(lever, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.POWERED, true));
        yard.put(ship.yard.offset(LAMP), UNLIT); yard.put(ship.yard.offset(lever), Blocks.LEVER.defaultBlockState());
        watch.changed(ship.yard.offset(LAMP)); watch.changed(ship.yard.offset(LAMP)); watch.changed(ship.yard.offset(lever));
        assertEquals(List.of(ship), watch.apply(List.of(ship), yard::get, 0));
        assertEquals(1, ship.revision);
        // Drained: the next tick has nothing to do.
        assertEquals(List.of(), watch.apply(List.of(ship), yard::get, 1)); assertEquals(1, ship.revision);
    }

    @Test void aChangeTheHullAlreadyHoldsSendsNothing() {
        // The use's own resync already stored the lever's new state; its block change arrives a tick later and must not resend.
        Ship ship = ship(3); HullWatch watch = new HullWatch(); Map<BlockPos, BlockState> yard = new HashMap<>();
        yard.put(ship.yard.offset(LAMP), LIT);
        watch.changed(ship.yard.offset(LAMP));
        assertEquals(List.of(), watch.apply(List.of(ship), yard::get, 0));
        assertEquals(0, ship.revision);
    }

    @Test void cellsOutsideTheHullAreIgnored() {
        Ship ship = ship(3); HullWatch watch = new HullWatch(); Map<BlockPos, BlockState> yard = new HashMap<>();
        BlockPos outside = ship.yard.offset(40, 0, 40);
        yard.put(outside, Blocks.STONE.defaultBlockState());
        watch.changed(outside);
        assertEquals(List.of(), watch.apply(List.of(ship), yard::get, 0));
        assertFalse(ship.blocks.containsKey(new BlockPos(40, 0, 40))); assertEquals(0, ship.revision);
    }

    @Test void aCellTurnedToAirIsLeftToTheRefresh() {
        // The refresh tells a deleted shipyard from an edited hull by every stored block reading air; a cell written here as air would hide that.
        Ship ship = ship(3); HullWatch watch = new HullWatch(); Map<BlockPos, BlockState> yard = new HashMap<>();
        yard.put(ship.yard.offset(LAMP), Blocks.AIR.defaultBlockState());
        watch.changed(ship.yard.offset(LAMP));
        assertEquals(List.of(), watch.apply(List.of(ship), yard::get, 0));
        assertEquals(LIT, ship.blocks.get(LAMP)); assertEquals(0, ship.revision);
    }

    @Test void onlyActiveAwakeShipsAreUpdatedAndOtherRegionsAreLeftAlone() {
        Ship asleep = ship(3), docking = ship(4), awake = ship(5), untouched = ship(6);
        asleep.dormant = true; docking.phase = "docking";
        HullWatch watch = new HullWatch(); Map<BlockPos, BlockState> yard = new HashMap<>();
        for (Ship ship : List.of(asleep, docking, awake, untouched)) yard.put(ship.yard.offset(LAMP), UNLIT);
        for (Ship ship : List.of(asleep, docking, awake)) watch.changed(ship.yard.offset(LAMP));
        assertEquals(List.of(awake), watch.apply(List.of(asleep, docking, awake, untouched), yard::get, 0));
        assertEquals(LIT, asleep.blocks.get(LAMP)); assertEquals(LIT, docking.blocks.get(LAMP)); assertEquals(LIT, untouched.blocks.get(LAMP));
        // The dropped cells are not held over: the refresh reads them when the ship wakes or finishes its transfer.
        asleep.dormant = false; docking.phase = "active";
        assertEquals(List.of(), watch.apply(List.of(asleep, docking), yard::get, 1));
    }

    @Test void cellsGatheredPerShipEachTickAreCapped() {
        Ship ship = ship(3); HullWatch watch = new HullWatch(); Map<BlockPos, BlockState> yard = new HashMap<>();
        int stored = 0;
        for (int i = 0; i < HullWatch.CAP + 100; i++) {
            BlockPos local = new BlockPos(i % 64, 10 + i / 4096, (i / 64) % 64);
            ship.blocks.put(local, LIT); yard.put(ship.yard.offset(local), UNLIT); watch.changed(ship.yard.offset(local));
        }
        assertEquals(HullWatch.CAP, watch.pending(ShipSavedData.regionOf(ship.yard)));
        watch.apply(List.of(ship), yard::get, 0);
        for (BlockState state : ship.blocks.values()) if (state == UNLIT) stored++;
        assertEquals(HullWatch.CAP, stored); assertEquals(1, ship.revision);
    }
    @Test void aSecondChangeOneTickLaterWaitsForTheWindowAndGoesOutWithNothingDropped() {
        Ship ship = ship(3); HullWatch watch = new HullWatch(); Map<BlockPos, BlockState> yard = new HashMap<>();
        BlockPos lever = new BlockPos(1, 3, 3);
        ship.blocks.put(lever, Blocks.LEVER.defaultBlockState());
        // The first change goes out on the next tick.
        yard.put(ship.yard.offset(LAMP), UNLIT); watch.changed(ship.yard.offset(LAMP));
        assertEquals(List.of(ship), watch.apply(List.of(ship), yard::get, 100)); assertEquals(1, ship.revision);
        // The second, a tick later, is held for the rest of the window and kept, not dropped.
        BlockState pulled = Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.POWERED, true);
        yard.put(ship.yard.offset(lever), pulled); watch.changed(ship.yard.offset(lever));
        for (long tick = 101; tick < 100 + HullWatch.WINDOW; tick++) {
            assertEquals(List.of(), watch.apply(List.of(ship), yard::get, tick));
            assertEquals(1, ship.revision); assertEquals(Blocks.LEVER.defaultBlockState(), ship.blocks.get(lever));
        }
        assertEquals(4, HullWatch.WINDOW);
        assertEquals(List.of(ship), watch.apply(List.of(ship), yard::get, 100 + HullWatch.WINDOW));
        assertEquals(2, ship.revision); assertEquals(pulled, ship.blocks.get(lever));
    }

    @Test void oneShipsWindowDoesNotHoldAnother() {
        Ship first = ship(3), second = ship(4); HullWatch watch = new HullWatch(); Map<BlockPos, BlockState> yard = new HashMap<>();
        yard.put(first.yard.offset(LAMP), UNLIT); yard.put(second.yard.offset(LAMP), UNLIT);
        watch.changed(first.yard.offset(LAMP));
        assertEquals(List.of(first), watch.apply(List.of(first, second), yard::get, 10));
        watch.changed(second.yard.offset(LAMP));
        assertEquals(List.of(second), watch.apply(List.of(first, second), yard::get, 11));
    }

    @Test void aChangeThatMovedNothingOpensNoWindow() {
        // The lever's own block change, already stored by the use's resync, must not hold back the lamp that follows it.
        Ship ship = ship(3); HullWatch watch = new HullWatch(); Map<BlockPos, BlockState> yard = new HashMap<>();
        yard.put(ship.yard.offset(LAMP), LIT); watch.changed(ship.yard.offset(LAMP));
        assertEquals(List.of(), watch.apply(List.of(ship), yard::get, 20));
        yard.put(ship.yard.offset(LAMP), UNLIT); watch.changed(ship.yard.offset(LAMP));
        assertEquals(List.of(ship), watch.apply(List.of(ship), yard::get, 21));
    }
}
