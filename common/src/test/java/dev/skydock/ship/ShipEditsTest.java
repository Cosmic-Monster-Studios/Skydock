package dev.skydock.ship;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ShipEditsTest {
    private static BlockState WOOL, PLANKS, AIR;

    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        WOOL = Blocks.WHITE_WOOL.defaultBlockState(); PLANKS = Blocks.OAK_PLANKS.defaultBlockState(); AIR = Blocks.AIR.defaultBlockState();
    }

    private static Ship hull() {
        Ship s = new Ship();
        s.blocks.put(BlockPos.ZERO, WOOL); s.blocks.put(new BlockPos(1, 0, 0), PLANKS);
        s.blueprint.putAll(s.blocks);
        return s;
    }

    @Test void neverAddsACell() {
        Ship s = hull(); BlockPos outside = new BlockPos(5, 5, 5);
        var accepted = ShipEdits.accepted(s.blocks, Map.of(outside, WOOL, BlockPos.ZERO, AIR));
        assertEquals(Map.of(BlockPos.ZERO, AIR), accepted);
        ShipEdits.record(s, accepted);
        assertEquals(2, s.blocks.size()); assertFalse(s.blocks.containsKey(outside));
    }
    @Test void anEmptiedCellKeepsItsKey() { Ship s = hull(); ShipEdits.record(s, Map.of(BlockPos.ZERO, AIR)); assertTrue(s.blocks.containsKey(BlockPos.ZERO)); assertTrue(s.blocks.get(BlockPos.ZERO).isAir()); }
    @Test void unchangedCellsAreSkipped() { assertTrue(ShipEdits.accepted(hull().blocks, Map.of(BlockPos.ZERO, WOOL)).isEmpty()); }
    @Test void aBatchBumpsTheRevisionOnce() {
        Ship s = hull(); int before = s.revision;
        ShipEdits.record(s, Map.of(BlockPos.ZERO, AIR, new BlockPos(1, 0, 0), AIR)); assertEquals(before + 1, s.revision);
        ShipEdits.record(s, Map.of()); assertEquals(before + 1, s.revision);
    }
    @Test void theBlueprintIsNeverChanged() { Ship s = hull(); var plan = Map.copyOf(s.blueprint); ShipEdits.record(s, Map.of(BlockPos.ZERO, AIR)); assertEquals(plan, s.blueprint); }
    @Test void onlyAnActiveShipWithItsYardIsEditable() {
        Ship s = hull(); assertTrue(ShipEdits.editable(s));
        s.phase = "redocking"; assertFalse(ShipEdits.editable(s)); s.phase = "launching"; assertFalse(ShipEdits.editable(s));
        s.phase = "active"; s.yardLost = true; assertFalse(ShipEdits.editable(s));
    }
    @Test void aCellHoldingABlockEntityKeepsItsBlock() {
        BlockState chest = Blocks.CHEST.defaultBlockState();
        assertFalse(ShipEdits.replaceable(true, chest, AIR), "a container's contents would spill");
        assertTrue(ShipEdits.replaceable(true, chest, chest.setValue(ChestBlock.FACING, Direction.EAST)), "the same block keeps its block entity");
        assertTrue(ShipEdits.replaceable(false, WOOL, AIR));
    }
    @Test void byYardFindsTheShipWhoseRegionHoldsThePosition() {
        Ship a = new Ship(); a.yard = ShipSavedData.yardOf(3); Ship b = new Ship(); b.yard = ShipSavedData.yardOf(1004);
        assertSame(a, ShipManager.byYard(List.of(a, b), ShipSavedData.yardOf(3).offset(17, 9, 200)));
        assertSame(b, ShipManager.byYard(List.of(a, b), ShipSavedData.yardOf(1004).offset(255, 0, 0)));
        assertNull(ShipManager.byYard(List.of(a, b), ShipSavedData.yardOf(2)));
    }
}
