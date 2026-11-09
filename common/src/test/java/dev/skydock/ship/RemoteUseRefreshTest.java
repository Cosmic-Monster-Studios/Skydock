package dev.skydock.ship;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RemoteUseRefreshTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    @Test void aUseThatChangesTheCellBumpsTheRevisionAndResyncsOnce() {
        Ship ship = new Ship(); int[] resyncs = {0};
        BlockState off = Blocks.LEVER.defaultBlockState(), on = off.setValue(BlockStateProperties.POWERED, true);
        assertTrue(ShipInteractions.resyncAfterUse(ship, off, on, () -> resyncs[0]++));
        assertEquals(1, ship.revision); assertEquals(1, resyncs[0]);
    }
    @Test void aUseThatChangesNoBlockStateSendsNothing() {
        Ship ship = new Ship(); int[] resyncs = {0}; BlockState chest = Blocks.CHEST.defaultBlockState();
        assertFalse(ShipInteractions.resyncAfterUse(ship, chest, chest, () -> resyncs[0]++));
        assertEquals(0, ship.revision); assertEquals(0, resyncs[0]);
    }
}
