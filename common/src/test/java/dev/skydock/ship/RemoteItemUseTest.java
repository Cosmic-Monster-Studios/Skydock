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
        }, () -> { calls.add("plain"); return plain; }, () -> false, hand -> false);
    }
    /** The same with gardening: {@code ripe} is whether the block is a ripe crop, {@code sows} the hand whose item gardens, or null. */
    private boolean garden(boolean secondary, boolean editable, InteractionResult plain, boolean ripe, InteractionHand sows) {
        return ShipInteractions.useAboard(secondary, true, editable, hand -> {
            calls.add("item " + hand);
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }, () -> { calls.add("plain"); return plain; }, () -> { calls.add("pick"); return ripe; }, hand -> { calls.add("garden " + hand); return hand == sows; });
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
    @Test void aRipeCropIsPickedWhateverIsInHand() {
        assertTrue(garden(false, true, InteractionResult.PASS, true, InteractionHand.MAIN_HAND));
        assertEquals(List.of("item MAIN_HAND", "pick"), calls);
    }
    @Test void seedsAreSownOnceTheBlockHasNoUseForThem() {
        assertTrue(garden(false, true, InteractionResult.PASS, false, InteractionHand.MAIN_HAND));
        assertEquals(List.of("item MAIN_HAND", "pick", "plain", "garden MAIN_HAND"), calls);
    }
    @Test void aBlockThatAnswersTheUseLeavesTheSeedsInHand() {
        assertTrue(garden(false, true, InteractionResult.SUCCESS, false, InteractionHand.MAIN_HAND));
        assertEquals(List.of("item MAIN_HAND", "pick", "plain"), calls);
    }
    @Test void seedsInTheOffHandAreSownWhenTheMainHandDoesNothing() {
        assertTrue(garden(false, true, InteractionResult.PASS, false, InteractionHand.OFF_HAND));
        assertEquals(List.of("item MAIN_HAND", "pick", "plain", "garden MAIN_HAND", "item OFF_HAND", "garden OFF_HAND"), calls);
    }
    @Test void sneakingSowsButPicksNothing() {
        assertTrue(garden(true, true, InteractionResult.SUCCESS, true, InteractionHand.OFF_HAND));
        assertEquals(List.of("garden MAIN_HAND", "garden OFF_HAND"), calls, "the block's own uses and the picking are skipped, as in the world");
    }
    @Test void aHullThatCannotBeEditedIsNeverGardened() {
        assertFalse(garden(false, false, InteractionResult.PASS, true, InteractionHand.MAIN_HAND));
        assertEquals(List.of("plain"), calls);
    }
}
