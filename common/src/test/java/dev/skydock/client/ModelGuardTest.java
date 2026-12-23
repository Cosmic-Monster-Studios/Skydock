package dev.skydock.client;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** One mod's faulty block must not take the rest of the ship with it. */
class ModelGuardTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void aModelThatThrowsIsDrawnPlain() {
        List<String> drawn = new ArrayList<>();
        ModelGuard.draw(Blocks.BARREL, () -> { throw new IllegalStateException("the mod's own fault"); }, () -> drawn.add("plain"));
        assertEquals(List.of("plain"), drawn);
        ModelGuard.draw(Blocks.BARREL, () -> drawn.add("own"), () -> drawn.add("plain"));
        assertEquals(List.of("plain", "own"), drawn, "a later one that works is drawn as its mod does");
    }
    @Test void aBlockThatCannotBeDrawnAtAllLeavesTheRestOfTheShip() {
        assertDoesNotThrow(() -> ModelGuard.draw(Blocks.BARREL, () -> { throw new IllegalStateException("own"); }, () -> { throw new IllegalStateException("plain"); }));
    }
    @Test void aBlockEntityThatCannotReadItsDataIsLeftOut() {
        assertNull(ModelGuard.make(Blocks.BARREL, () -> { throw new IllegalStateException("the mod's own fault"); }));
        assertEquals("made", ModelGuard.make(Blocks.BARREL, () -> "made"));
    }
    @Test void aCallMissingFromAnotherModIsAFaultToo() {
        List<String> drawn = new ArrayList<>();
        ModelGuard.draw(Blocks.CHEST, () -> { throw new NoSuchMethodError("an older library"); }, () -> drawn.add("plain"));
        assertEquals(List.of("plain"), drawn);
    }
}
