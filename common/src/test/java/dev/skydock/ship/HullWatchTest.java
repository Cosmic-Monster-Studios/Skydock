package dev.skydock.ship;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

    /** What a storage block shows: its wood, its item, its count. */
    private static CompoundTag look(int n) { CompoundTag look = new CompoundTag(); look.putInt("count", n); return look; }

    @Test void aChangedLookMovesTheRevisionAndNamesItsCell() {
        Ship ship = ship(3); HullWatch watch = new HullWatch(); BlockPos at = ship.yard.offset(LAMP);
        watch.look(at);
        assertEquals(List.of(ship), watch.apply(List.of(ship), pos -> LIT, pos -> look(1), 0));
        assertEquals(1, ship.revision); assertEquals(Set.of(LAMP), ship.touched);
    }
    @Test void aLookThatIsWhatWasLastSentIsDropped() {
        Ship ship = ship(3); HullWatch watch = new HullWatch(); BlockPos at = ship.yard.offset(LAMP);
        watch.look(at); watch.apply(List.of(ship), pos -> LIT, pos -> look(1), 0);
        watch.look(at);
        assertEquals(List.of(), watch.apply(List.of(ship), pos -> LIT, pos -> look(1), HullWatch.LOOK_WINDOW)); assertEquals(1, ship.revision);
    }
    @Test void looksGoOutOnceASecondWithTheLatest() {
        Ship ship = ship(3); HullWatch watch = new HullWatch(); BlockPos at = ship.yard.offset(LAMP); Map<BlockPos, CompoundTag> looks = new HashMap<>();
        looks.put(at, look(1)); watch.look(at); watch.apply(List.of(ship), pos -> LIT, looks::get, 0); ship.touched.clear();
        looks.put(at, look(2)); watch.look(at);
        for (long tick = 5; tick < 20; tick++) assertEquals(List.of(), watch.apply(List.of(ship), pos -> LIT, looks::get, tick), "tick " + tick);
        assertEquals(List.of(ship), watch.apply(List.of(ship), pos -> LIT, looks::get, 20));
        assertEquals(look(2), ship.looks.get(LAMP)); assertEquals(Set.of(LAMP), ship.touched); assertEquals(2, ship.revision);
    }
    @Test void aLookAtABlockThatIsGoneIsForgotten() {
        Ship ship = ship(3); HullWatch watch = new HullWatch(); BlockPos at = ship.yard.offset(LAMP);
        watch.look(at);
        assertEquals(List.of(), watch.apply(List.of(ship), pos -> Blocks.AIR.defaultBlockState(), pos -> look(1), 0));
        assertEquals(0, ship.revision); assertEquals(Set.of(), ship.touched); assertEquals(0, watch.pending(3));
    }
    @Test void aCellSentForItsStateHasItsLookSentAgain() {
        // A barrel that opened went out with the count it had then, so the count it goes back to is news though it was sent before.
        Ship ship = ship(3); HullWatch watch = new HullWatch(); BlockPos at = ship.yard.offset(LAMP);
        watch.look(at); watch.apply(List.of(ship), pos -> LIT, pos -> look(1), 0);
        assertEquals(Set.of(LAMP), ship.carry(Set.of())); assertEquals(Set.of(), ship.touched, "carried once");
        assertEquals(Set.of(), ship.carry(Set.of(LAMP)));
        watch.look(at);
        assertEquals(List.of(ship), watch.apply(List.of(ship), pos -> LIT, pos -> look(1), 20)); assertEquals(Set.of(LAMP), ship.touched);
    }
    @Test void aTagTheBlockGoesOnWritingIsNotTakenForWhatWasSent() {
        Ship ship = ship(3); HullWatch watch = new HullWatch(); BlockPos at = ship.yard.offset(LAMP); CompoundTag live = look(1);
        watch.look(at); watch.apply(List.of(ship), pos -> LIT, pos -> live, 0);
        live.putInt("count", 2); watch.look(at);
        assertEquals(List.of(ship), watch.apply(List.of(ship), pos -> LIT, pos -> live, 20));
    }
    @Test void aLampStillGoesOutWhileALookWaits() {
        Ship ship = ship(3); HullWatch watch = new HullWatch(); BlockPos at = ship.yard.offset(LAMP), chest = BlockPos.ZERO;
        watch.look(ship.yard.offset(chest)); watch.apply(List.of(ship), pos -> pos.equals(at) ? LIT : Blocks.OAK_PLANKS.defaultBlockState(), pos -> look(1), 0);
        watch.look(ship.yard.offset(chest)); watch.changed(at);
        assertEquals(List.of(ship), watch.apply(List.of(ship), pos -> pos.equals(at) ? UNLIT : Blocks.OAK_PLANKS.defaultBlockState(), pos -> look(2), 4));
        assertEquals(UNLIT, ship.blocks.get(LAMP)); assertEquals(look(1), ship.looks.get(chest), "the look keeps to its second");
    }
}
