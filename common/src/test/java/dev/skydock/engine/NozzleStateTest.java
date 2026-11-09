package dev.skydock.engine;

import dev.skydock.block.Era;
import dev.skydock.engine.DriveNetworks.Network;
import dev.skydock.engine.DriveNetworks.Nozzle;
import dev.skydock.ship.NozzleJob;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A network's jets as counts and capacities: only unblocked jets count, and only networks with a burned engine are live. */
class NozzleStateTest {
    private static Nozzle jet(int x, NozzleJob job, boolean blocked, boolean offCentre) {
        return new Nozzle(new BlockPos(x, 64, 0), job, 2.0, blocked, offCentre);
    }

    private static Network network(BlockPos engine, Nozzle... nozzles) { return new Network(Era.STEAM, List.of(engine), List.of(nozzles)); }

    @Test void ofCountsOnlyUnblockedNozzles() {
        Network n = network(BlockPos.ZERO,
                jet(0, NozzleJob.MAIN, false, false), jet(1, NozzleJob.MAIN, true, false),
                jet(2, NozzleJob.REVERSE, false, false),
                jet(3, NozzleJob.SIDE, false, true), jet(4, NozzleJob.SIDE, false, false),
                jet(5, NozzleJob.LIFT, false, false), jet(6, NozzleJob.LIFT, false, false), jet(7, NozzleJob.LIFT, false, false), jet(8, NozzleJob.LIFT, false, false),
                jet(9, NozzleJob.TRIM, false, false));
        assertEquals(new NozzleState(2.0, 2.0, 1, 2, 4, 1), NozzleState.of(n));
        assertEquals(NozzleState.NONE, NozzleState.fitted(DriveNetworks.NONE));
    }

    @Test void liveTakesOnlyNetworksWithABurnedEngine() {
        BlockPos a = new BlockPos(0, 64, 0), b = new BlockPos(20, 64, 0);
        Network first = network(a, jet(0, NozzleJob.MAIN, false, false), jet(1, NozzleJob.LIFT, false, false));
        Network second = network(b, jet(20, NozzleJob.MAIN, false, false), jet(21, NozzleJob.MAIN, false, false), jet(22, NozzleJob.SIDE, false, true));
        DriveNetworks nets = new DriveNetworks(List.of(first, second));
        assertEquals(NozzleState.of(second), NozzleState.live(nets, b::equals));
        assertEquals(NozzleState.NONE, NozzleState.live(nets, p -> false));
        assertEquals(NozzleState.of(first).plus(NozzleState.of(second)), NozzleState.fitted(nets));
        assertEquals(new NozzleState(6.0, 0, 1, 1, 1, 0), NozzleState.fitted(nets));
    }
}
