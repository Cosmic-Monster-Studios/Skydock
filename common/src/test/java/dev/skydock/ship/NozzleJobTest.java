package dev.skydock.ship;

import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** A nozzle's job follows the way it blows; forward is -z, so a nozzle blowing south drives the ship ahead. */
class NozzleJobTest {
    @Test void aNozzlesJobIsWhereItBlows() {
        assertEquals(NozzleJob.MAIN, NozzleJob.of(Direction.SOUTH));
        assertEquals(NozzleJob.REVERSE, NozzleJob.of(Direction.NORTH));
        assertEquals(NozzleJob.SIDE, NozzleJob.of(Direction.EAST));
        assertEquals(NozzleJob.SIDE, NozzleJob.of(Direction.WEST));
        assertEquals(NozzleJob.LIFT, NozzleJob.of(Direction.DOWN));
        assertEquals(NozzleJob.TRIM, NozzleJob.of(Direction.UP));
    }
}
