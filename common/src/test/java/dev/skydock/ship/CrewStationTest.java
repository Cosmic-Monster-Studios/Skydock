package dev.skydock.ship;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class CrewStationTest {
    // A static block, not @BeforeAll: the state below is built when the class initialises, before any @BeforeAll runs.
    static { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    private static final BlockState GUN_NORTH = Blocks.FURNACE.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH);

    @Test void aCannonsCrewStandsOneBlockBehindTheBreech() {
        assertEquals(new Vec3(.5, 0, 1.5), CrewStation.offset(Direction.NORTH, true));
        assertEquals(new Vec3(-.5, 0, .5), CrewStation.offset(Direction.EAST, true));
        assertEquals(new Vec3(.5, 0, -.5), CrewStation.offset(Direction.SOUTH, true));
        assertEquals(new Vec3(1.5, 0, .5), CrewStation.offset(Direction.WEST, true));
    }
    @Test void aSeatStillCarriesItsSitterAtTheCellCentre() {
        assertEquals(new Vec3(.5, .5, .5), CrewStation.offset(Direction.NORTH, false), "today's seat position, ShipManager.java:807");
    }
    @Test void onlyACannonWithAHorizontalFacingTakesTheCrewOffset() {
        assertEquals(new Vec3(.5, 0, 1.5), CrewStation.offset(GUN_NORTH, s -> s.is(Blocks.FURNACE)));
        assertEquals(new Vec3(.5, .5, .5), CrewStation.offset(Blocks.OAK_STAIRS.defaultBlockState(), s -> s.is(Blocks.FURNACE)), "not a cannon");
        assertEquals(new Vec3(.5, .5, .5), CrewStation.offset(Blocks.DISPENSER.defaultBlockState(), s -> true), "a six-way FACING sits at the centre and never throws");
    }
    @Test void manningIsRefusedWhileTheCrewCellHoldsABlock() {
        Ship ship = new Ship(); BlockPos gun = new BlockPos(4, 1, 4), behind = new BlockPos(4, 1, 5);
        ship.blocks.put(gun, GUN_NORTH);
        assertEquals(behind, CrewStation.crewCell(gun, Direction.NORTH));
        assertFalse(CrewStation.blocked(ship, gun, Direction.NORTH));
        ship.blocks.put(behind, Blocks.OAK_PLANKS.defaultBlockState()); assertTrue(CrewStation.blocked(ship, gun, Direction.NORTH));
        ship.blocks.put(behind, Blocks.AIR.defaultBlockState()); assertFalse(CrewStation.blocked(ship, gun, Direction.NORTH), "a cell broken to air is free");
        ship.blocks.put(behind.above(), Blocks.OAK_PLANKS.defaultBlockState()); assertTrue(CrewStation.blocked(ship, gun, Direction.NORTH), "head room");
    }
    @Test void onlyACannonCellCountsAsManned() {
        Ship ship = new Ship(); UUID gunner = UUID.randomUUID(); BlockPos gun = new BlockPos(4, 1, 4), seat = new BlockPos(1, 1, 1);
        ship.blocks.put(gun, GUN_NORTH); ship.blocks.put(seat, Blocks.OAK_STAIRS.defaultBlockState());
        Predicate<BlockState> cannon = s -> s.is(Blocks.FURNACE);
        ship.seated.put(gunner, gun); assertEquals(gun, CrewStation.manned(ship, gunner, cannon));
        ship.seated.put(gunner, seat); assertNull(CrewStation.manned(ship, gunner, cannon));
        assertNull(CrewStation.manned(ship, UUID.randomUUID(), cannon));
    }
    @Test void aGunnerWhoseCrewCellFillsStandsDown() {
        Ship ship = new Ship(); UUID gunner = UUID.randomUUID(), sitter = UUID.randomUUID();
        BlockPos gun = new BlockPos(4, 1, 4), behind = new BlockPos(4, 1, 5), seat = new BlockPos(1, 1, 1);
        BlockState seatNorth = Blocks.OAK_STAIRS.defaultBlockState();
        ship.blocks.put(gun, GUN_NORTH); ship.blocks.put(seat, seatNorth); ship.blocks.put(new BlockPos(1, 1, 2), Blocks.OAK_PLANKS.defaultBlockState());
        Predicate<BlockState> cannon = s -> s.is(Blocks.FURNACE);
        ship.seated.put(gunner, gun); ship.seated.put(sitter, seat);
        assertFalse(CrewStation.crowdedOut(ship, gunner, cannon));
        ship.blocks.put(behind, Blocks.OAK_PLANKS.defaultBlockState());
        assertTrue(CrewStation.crowdedOut(ship, gunner, cannon));
        assertFalse(CrewStation.crowdedOut(ship, sitter, cannon), "a seat is never crowded out by the block behind it");
        assertFalse(CrewStation.crowdedOut(ship, UUID.randomUUID(), cannon), "nobody manning, nobody stands down");
    }
}
