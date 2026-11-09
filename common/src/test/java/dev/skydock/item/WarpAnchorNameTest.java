package dev.skydock.item;

import dev.skydock.item.WarpAnchorItem.Binding;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WarpAnchorNameTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    static final Binding BOUND = new Binding(Level.OVERWORLD, new BlockPos(40, 70, -12));

    @Test void bindingCopiesTheShipsName() {
        ItemStack stack = new ItemStack(Items.COMPASS); WarpAnchorItem.write(stack, BOUND, "Kestrel");
        assertEquals(BOUND, WarpAnchorItem.binding(stack).orElseThrow()); assertEquals("Kestrel", WarpAnchorItem.shipName(stack));
    }
    @Test void rebindingAnUnnamedShipForgetsTheOldName() {
        ItemStack stack = new ItemStack(Items.COMPASS); WarpAnchorItem.write(stack, BOUND, "Kestrel"); WarpAnchorItem.write(stack, BOUND, "");
        assertEquals("", WarpAnchorItem.shipName(stack));
        assertFalse(stack.get(DataComponents.CUSTOM_DATA).copyTag().contains("ShipName"));
    }
    @Test void anAnchorFromBeforeNamesReadsUnnamed() {
        ItemStack stack = new ItemStack(Items.COMPASS); stack.set(DataComponents.CUSTOM_DATA, CustomData.of(BOUND.save()));
        assertEquals("", WarpAnchorItem.shipName(stack)); assertEquals(BOUND, WarpAnchorItem.binding(stack).orElseThrow());
    }
    @Test void aHandEditedNameIsCleaned() {
        CompoundTag tag = BOUND.save(); tag.putString("ShipName", "§c" + "y".repeat(300));
        ItemStack stack = new ItemStack(Items.COMPASS); stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        assertEquals("y".repeat(128), WarpAnchorItem.shipName(stack));
    }
}
