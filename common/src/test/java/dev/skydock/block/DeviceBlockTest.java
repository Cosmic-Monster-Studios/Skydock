package dev.skydock.block;

import net.minecraft.world.level.block.EntityBlock;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DeviceBlockTest {
    @Test void onlyThePartKindsCarryABlockEntity() {
        assertFalse(EntityBlock.class.isAssignableFrom(DeviceBlock.class), "helm, clamp, seat and ballast have no block entity, so pistons and other mods can move them");
        assertTrue(EntityBlock.class.isAssignableFrom(PartDeviceBlock.class));
        assertTrue(DeviceBlock.class.isAssignableFrom(PartDeviceBlock.class));
    }
    @Test void theBellIsAnAnimatedKind() {
        assertTrue(DeviceBlock.Kind.BELL.animated, "its swing is a piece a part renderer draws, so it is built as a PartDeviceBlock");
    }
}
