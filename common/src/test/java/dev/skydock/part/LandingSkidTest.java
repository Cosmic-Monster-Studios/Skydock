package dev.skydock.part;

import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Rotation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LandingSkidTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void quarterTurnsSwapTheRunnersAndHalfTurnsKeepThem() {
        assertEquals(Direction.Axis.X, LandingSkidBlock.rotateAxis(Direction.Axis.Z, Rotation.CLOCKWISE_90));
        assertEquals(Direction.Axis.Z, LandingSkidBlock.rotateAxis(Direction.Axis.X, Rotation.COUNTERCLOCKWISE_90));
        assertEquals(Direction.Axis.Z, LandingSkidBlock.rotateAxis(Direction.Axis.Z, Rotation.CLOCKWISE_180));
        assertEquals(Direction.Axis.X, LandingSkidBlock.rotateAxis(Direction.Axis.X, Rotation.NONE));
    }
}
