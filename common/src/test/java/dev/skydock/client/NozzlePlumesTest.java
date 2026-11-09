package dev.skydock.client;

import dev.skydock.block.Era;
import dev.skydock.ship.NozzleJob;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Jet plumes: four particles a tick per live jet at full output, from the mouth, along the way the jet blows. */
class NozzlePlumesTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static NozzlePlumes.Jet jet(Direction blows) { return new NozzlePlumes.Jet(BlockPos.ZERO, blows, Era.STEAM); }

    @Test void theRateIsFourATickPerLiveJetAtFullOutput() {
        assertEquals(80, NozzlePlumes.rate(List.of(jet(Direction.SOUTH)), 1, false, false), 1e-9);
        List<NozzlePlumes.Jet> three = List.of(jet(Direction.SOUTH), jet(Direction.EAST), jet(Direction.NORTH));
        assertEquals(80 * 3 * .5, NozzlePlumes.rate(three, -.5, true, true), 1e-9, "astern counts as output too; no floor for these jobs");
        assertEquals(0, NozzlePlumes.rate(List.of(), 1, true, true), 1e-9);
        assertEquals(0, NozzlePlumes.rate(three, 0, true, true), 1e-9);
    }

    @Test void liftJetsPlumeAtOneATickWhileTheyHoldTheShipUpAndTrimJetsWhileItDescends() {
        assertEquals(NozzleJob.LIFT, jet(Direction.DOWN).job());
        assertEquals(20, NozzlePlumes.jetRate(NozzleJob.LIFT, 0, true, false), 1e-9, "hovering at zero throttle");
        assertEquals(0, NozzlePlumes.jetRate(NozzleJob.LIFT, 0, false, false), 1e-9, "landed or moored, no floor");
        assertEquals(80, NozzlePlumes.jetRate(NozzleJob.LIFT, 1, true, false), 1e-9, "the floor never lowers the output rate");
        assertEquals(20, NozzlePlumes.jetRate(NozzleJob.TRIM, 0, false, true), 1e-9);
        assertEquals(0, NozzlePlumes.jetRate(NozzleJob.TRIM, 0, true, false), 1e-9, "trim jets need a descent");
        assertEquals(0, NozzlePlumes.jetRate(NozzleJob.MAIN, 0, true, true), 1e-9);

        assertTrue(NozzlePlumes.airborne(true, false, false));
        assertFalse(NozzlePlumes.airborne(true, true, false), "landed");
        assertFalse(NozzlePlumes.airborne(true, false, true), "moored");
        assertFalse(NozzlePlumes.airborne(false, false, false), "not powered");
        assertTrue(NozzlePlumes.descending(true, -.02));
        assertFalse(NozzlePlumes.descending(true, -.005));
        assertFalse(NozzlePlumes.descending(false, -.5));
    }

    @Test void aPuffComesFromAJetPickedByItsRate() {
        NozzlePlumes.Jet main = jet(Direction.SOUTH), lift = jet(Direction.DOWN);
        List<NozzlePlumes.Jet> jets = List.of(main, lift);
        // Hovering at zero throttle only the lift jet plumes.
        assertSame(lift, NozzlePlumes.pick(jets, 0, true, false, 0));
        assertSame(lift, NozzlePlumes.pick(jets, 0, true, false, .999));
        // At full output both make 80 a second: the first half of the roll is the main jet.
        assertSame(main, NozzlePlumes.pick(jets, 1, true, false, .25));
        assertSame(lift, NozzlePlumes.pick(jets, 1, true, false, .75));
        assertNull(NozzlePlumes.pick(jets, 0, false, false, .5), "nothing plumes");
    }

    @Test void puffsLeaveTheBlowingFaceAndDriftFasterWithOutput() {
        BlockPos cell = new BlockPos(2, 70, -3);
        assertEquals(new Vec3(2.5, 70.5, -2.0), NozzlePlumes.mouth(cell, Direction.SOUTH));
        assertEquals(new Vec3(2.5, 70, -2.5), NozzlePlumes.mouth(cell, Direction.DOWN));
        assertEquals(.15, NozzlePlumes.speed(0), 1e-9);
        assertEquals(.40, NozzlePlumes.speed(-1), 1e-9);
        assertEquals(.275, NozzlePlumes.speed(.5), 1e-9);
    }

    @Test void steamJetsSootOneInFourExhaustOneInTwoAetherNever() {
        assertEquals(4, NozzlePlumes.sootOdds(Era.STEAM));
        assertEquals(2, NozzlePlumes.sootOdds(Era.TURBINE));
        assertEquals(0, NozzlePlumes.sootOdds(Era.AETHER));
    }
}
