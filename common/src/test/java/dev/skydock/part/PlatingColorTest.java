package dev.skydock.part;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class PlatingColorTest {
    static { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    static ItemStack of(Item item) { return new ItemStack(item); }

    @Test void eachNamedDyePaintsItsColourAndCyanIsTeal() {
        assertEquals(Optional.of(PlatingColor.WHITE), PlatingColor.fromDye(DyeColor.WHITE)); assertEquals(Optional.of(PlatingColor.BLACK), PlatingColor.fromDye(DyeColor.BLACK));
        assertEquals(Optional.of(PlatingColor.RED), PlatingColor.fromDye(DyeColor.RED)); assertEquals(Optional.of(PlatingColor.BLUE), PlatingColor.fromDye(DyeColor.BLUE));
        assertEquals(Optional.of(PlatingColor.GREEN), PlatingColor.fromDye(DyeColor.GREEN)); assertEquals(Optional.of(PlatingColor.YELLOW), PlatingColor.fromDye(DyeColor.YELLOW));
        assertEquals(Optional.of(PlatingColor.TEAL), PlatingColor.fromDye(DyeColor.CYAN));
    }
    @Test void otherDyesDoNothing() {
        for (DyeColor dye : List.of(DyeColor.ORANGE, DyeColor.MAGENTA, DyeColor.LIGHT_BLUE, DyeColor.LIME, DyeColor.PINK, DyeColor.GRAY, DyeColor.LIGHT_GRAY, DyeColor.PURPLE, DyeColor.BROWN))
            assertTrue(PlatingColor.fromDye(dye).isEmpty(), dye.getName());
    }
    @Test void aDyeRepaintsAndASpongeStrips() {
        assertEquals(Optional.of(PlatingColor.RED), PlatingColor.paint(of(Items.RED_DYE), PlatingColor.BRASS));
        assertEquals(Optional.of(PlatingColor.TEAL), PlatingColor.paint(of(Items.CYAN_DYE), PlatingColor.RED));
        assertEquals(Optional.of(PlatingColor.BRASS), PlatingColor.paint(of(Items.SPONGE), PlatingColor.RED));
        assertEquals(Optional.of(PlatingColor.BRASS), PlatingColor.paint(of(Items.WET_SPONGE), PlatingColor.TEAL));
    }
    @Test void nothingHappensAndNothingIsSpentWhenTheColourIsAlreadyThere() {
        assertTrue(PlatingColor.paint(of(Items.RED_DYE), PlatingColor.RED).isEmpty(), "a second click with the same dye");
        assertTrue(PlatingColor.paint(of(Items.CYAN_DYE), PlatingColor.TEAL).isEmpty(), "cyan on teal");
        assertTrue(PlatingColor.paint(of(Items.SPONGE), PlatingColor.BRASS).isEmpty());
        assertTrue(PlatingColor.paint(of(Items.STICK), PlatingColor.RED).isEmpty());
        assertTrue(PlatingColor.paint(of(Items.LIME_DYE), PlatingColor.RED).isEmpty(), "a dye with no colour");
    }
    @Test void onlyASurvivalDyeIsSpent() {
        assertTrue(PlatingColor.spends(of(Items.RED_DYE), false)); assertFalse(PlatingColor.spends(of(Items.RED_DYE), true));
        assertFalse(PlatingColor.spends(of(Items.SPONGE), false), "a sponge is a tool");
    }
    @Test void theEightColoursNameTheirBlockStates() {
        assertEquals(List.of("brass", "white", "black", "red", "blue", "green", "yellow", "teal"), Arrays.stream(PlatingColor.values()).map(PlatingColor::getSerializedName).toList());
    }
}
