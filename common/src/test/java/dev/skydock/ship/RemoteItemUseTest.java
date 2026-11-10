package dev.skydock.ship;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** A use on a block aboard follows vanilla's order: the held item on the block first, then the block on its own. */
class RemoteItemUseTest {
    private final List<String> calls = new ArrayList<>();

    private boolean route(boolean secondary, boolean held, boolean editable, ItemInteractionResult main, ItemInteractionResult off, InteractionResult plain) {
        return ShipInteractions.useAboard(secondary, held, editable, hand -> {
            calls.add("item " + hand);
            return hand == InteractionHand.MAIN_HAND ? main : off;
        }, () -> { calls.add("plain"); return plain; });
    }

    @Test void aBucketTheBlockTakesIsUsedOnItAndNothingElseRuns() {
        assertTrue(route(false, true, true, ItemInteractionResult.CONSUME, ItemInteractionResult.FAIL, InteractionResult.SUCCESS));
        assertEquals(List.of("item MAIN_HAND"), calls);
    }
    @Test void anItemTheBlockIgnoresFallsBackToTheBlocksOwnUse() {
        assertTrue(route(false, true, true, ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION, ItemInteractionResult.FAIL, InteractionResult.SUCCESS));
        assertEquals(List.of("item MAIN_HAND", "plain"), calls);
    }
    @Test void theOffHandIsTriedWhenTheMainHandDoesNothing() {
        assertTrue(route(false, true, true, ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION, ItemInteractionResult.CONSUME, InteractionResult.PASS));
        assertEquals(List.of("item MAIN_HAND", "plain", "item OFF_HAND"), calls);
    }
    @Test void theOffHandNeverFallsBackToThePlainUse() {
        assertFalse(route(false, true, true, ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION, ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION, InteractionResult.SUCCESS));
        assertEquals(List.of("item MAIN_HAND", "item OFF_HAND"), calls);
    }
    @Test void sneakingWithAnItemInHandSkipsTheBlock() {
        assertFalse(route(true, true, true, ItemInteractionResult.CONSUME, ItemInteractionResult.CONSUME, InteractionResult.SUCCESS));
        assertEquals(List.of(), calls);
    }
    @Test void sneakingEmptyHandedStillUsesTheBlock() {
        assertTrue(route(true, false, true, ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION, ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION, InteractionResult.SUCCESS));
        assertEquals(List.of("item MAIN_HAND", "plain"), calls);
    }
    @Test void aHullThatCannotBeEditedOnlyGetsThePlainUse() {
        assertTrue(route(false, true, false, ItemInteractionResult.CONSUME, ItemInteractionResult.CONSUME, InteractionResult.SUCCESS));
        assertEquals(List.of("plain"), calls);
    }
}
