package dev.skydock.ship;

import dev.skydock.Skydock;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class TransferMenuTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    /** A paused transfer closes a menu showing one of its hull's containers, either half of a double chest included, and leaves the rest open. */
    @Test void menusOnAPausedHullAreFound() {
        Container hull = new SimpleContainer(27), outside = new SimpleContainer(27), inventory = new SimpleContainer(36);
        Set<Container> held = Collections.newSetFromMap(new IdentityHashMap<>()); held.add(hull);
        assertTrue(ShipManager.backedBy(List.of(hull, inventory), held));
        assertTrue(ShipManager.backedBy(List.of(new CompoundContainer(outside, hull), inventory), held), "a double chest with one half in the hull");
        assertFalse(ShipManager.backedBy(List.of(outside, inventory), held));
        assertFalse(ShipManager.backedBy(List.of(new CompoundContainer(outside, new SimpleContainer(27))), held));
    }
    private static AbstractContainerMenu menu(MenuType<?> type) {
        return new AbstractContainerMenu(type, 1) {
            @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
            @Override public boolean stillValid(Player player) { return true; }
        };
    }
    /** A launch or redock closes other mods' screens near the berth, whatever they show; the dock's own stays, and a chest's is left to the rule above. */
    @Test void onlyAnotherModsScreenIsClosedByDistance() {
        assertTrue(Skydock.anotherMods(ResourceLocation.parse("sophisticatedstorage:storage")));
        assertFalse(Skydock.anotherMods(ResourceLocation.parse("minecraft:generic_9x3")));
        assertFalse(Skydock.anotherMods(ResourceLocation.parse("skydock:dock")), "the dock screen stays open");
        assertFalse(ShipManager.anotherMods(menu(MenuType.GENERIC_9x3)));
        assertFalse(ShipManager.anotherMods(menu(null)), "a horse's screen has no type");
    }
}
