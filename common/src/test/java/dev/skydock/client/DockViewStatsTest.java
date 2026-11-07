package dev.skydock.client;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The dock snapshot's turn, climb, gun and armour figures. */
class DockViewStatsTest {
    private static final BlockPos DOCK = new BlockPos(10, 64, -4);

    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    @AfterEach void reset() { DockView.clear(); }

    private static CompoundTag snapshot(CompoundTag stats) {
        CompoundTag data = new CompoundTag();
        data.putInt("Container", 7); data.putLong("Dock", DOCK.asLong()); data.putString("Tier", "SKIFF");
        data.put("Stats", stats);
        return data;
    }

    @Test void theSnapshotCarriesTurnClimbGunsAndArmour() {
        CompoundTag stats = new CompoundTag();
        stats.putDouble("Turn", 36.5); stats.putDouble("Climb", -.75); stats.putInt("Guns", 3); stats.putInt("Armour", 12);
        DockView.receive(snapshot(stats));
        DockView.Stats read = DockView.get(7, DOCK).stats();
        assertEquals(36.5, read.turnRate()); assertEquals(-.75, read.climbRate());
        assertEquals(3, read.guns()); assertEquals(12, read.armour());
    }

    @Test void anOlderServersSnapshotReadsZero() {
        DockView.receive(snapshot(new CompoundTag()));
        DockView.Stats read = DockView.get(7, DOCK).stats();
        assertEquals(0, read.turnRate()); assertEquals(0, read.climbRate());
        assertEquals(0, read.guns()); assertEquals(0, read.armour());
    }
}
