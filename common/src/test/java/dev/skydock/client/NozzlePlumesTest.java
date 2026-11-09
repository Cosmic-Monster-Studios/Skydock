package dev.skydock.client;

import dev.skydock.block.Era;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Jet plumes: four particles a tick per live jet at full output, from the mouth, along the way the jet blows. */
class NozzlePlumesTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void theRateIsFourATickPerLiveJetAtFullOutput() {
        assertEquals(80, NozzlePlumes.rate(1, 1), 1e-9);
        assertEquals(80 * 3 * .5, NozzlePlumes.rate(-.5, 3), 1e-9, "astern counts as output too");
        assertEquals(0, NozzlePlumes.rate(1, 0), 1e-9);
        assertEquals(0, NozzlePlumes.rate(0, 4), 1e-9);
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
