package dev.skydock.client;

import dev.skydock.network.PartNetwork;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The client keeps the level each Oil Tank aboard a ship last reported, for its sight glass. */
class OilLevelEventsTest {
    private static final UUID SHIP = new UUID(4, 2);
    private static final BlockPos CELL = new BlockPos(1, 2, 3);

    @AfterEach void forget() { ClientShipState.clear(); }

    @Test void aTankNeverHeardFromReadsEmpty() {
        assertEquals(0, ClientPartEvents.data(SHIP, CELL, PartNetwork.OIL_LEVEL));
    }

    @Test void theLatestLevelReplacesTheLast() {
        ClientPartEvents.record(new PartNetwork.PartEvent(SHIP, CELL, PartNetwork.OIL_LEVEL, 9), 100);
        ClientPartEvents.record(new PartNetwork.PartEvent(SHIP, CELL, PartNetwork.OIL_LEVEL, 4), 120);
        assertEquals(4, ClientPartEvents.data(SHIP, CELL, PartNetwork.OIL_LEVEL));
        assertEquals(0, ClientPartEvents.data(SHIP, CELL.above(), PartNetwork.OIL_LEVEL), "another tank keeps its own");
        assertEquals(120, ClientPartEvents.started(SHIP, CELL, PartNetwork.OIL_LEVEL));
    }

    @Test void levelsAreForgottenWithTheShip() {
        ClientPartEvents.record(new PartNetwork.PartEvent(SHIP, CELL, PartNetwork.OIL_LEVEL, 9), 100);
        ClientShipState.clear();
        assertEquals(0, ClientPartEvents.data(SHIP, CELL, PartNetwork.OIL_LEVEL));
    }
}
