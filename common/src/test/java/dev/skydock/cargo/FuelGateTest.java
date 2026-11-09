package dev.skydock.cargo;

import dev.skydock.Skydock;
import dev.skydock.data.DockTier;
import dev.skydock.data.ShipPattern;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Turbine designs give way to their steam twins in a pack without fuel oil, and a twin unlocks with its original. */
class FuelGateTest {
    private static final ResourceLocation CUTTER = ResourceLocation.parse("skydock:cruiser_cutter");
    /** A lectern stands in for the turbine controls, which are not registered in unit tests. */
    private static final Predicate<BlockState> TURBINE = s -> s.is(Blocks.LECTERN);

    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static ShipPattern pattern(String id, boolean turbine, boolean shopOnly, ResourceLocation twinOf) {
        List<ShipPattern.Block> blocks = List.of(new ShipPattern.Block(BlockPos.ZERO, Blocks.OAK_PLANKS.defaultBlockState(), false),
                new ShipPattern.Block(new BlockPos(1, 0, 0), (turbine ? Blocks.LECTERN : Blocks.FURNACE).defaultBlockState(), false));
        return new ShipPattern(Skydock.id(id), id, "", DockTier.CRUISER, blocks, shopOnly, twinOf);
    }

    @Test void turbineDesignsShowOnlyWithFuelOil() {
        assertTrue(Shop.fuelVisible(true, false, true), "a turbine design with oil is shown");
        assertFalse(Shop.fuelVisible(true, false, false), "a turbine design without oil is hidden");
    }

    @Test void twinsShowOnlyWithoutFuelOil() {
        assertFalse(Shop.fuelVisible(false, true, true), "a twin with oil is hidden");
        assertTrue(Shop.fuelVisible(false, true, false), "a twin without oil is shown");
    }

    @Test void plainDesignsAlwaysShow() {
        assertTrue(Shop.fuelVisible(false, false, true));
        assertTrue(Shop.fuelVisible(false, false, false));
    }

    @Test void onlyTheMarkerMakesATwin() {
        assertTrue(Shop.isTwin(pattern("cruiser_cutter_steam", false, false, CUTTER)));
        assertTrue(Shop.isTwin(pattern("any_name", false, false, CUTTER)), "the marker, whatever the id");
        assertFalse(Shop.isTwin(pattern("cruiser_cutter_steam", false, false, null)), "an id ending in _steam alone is not a twin");
        assertFalse(Shop.isTwin(pattern("cruiser_cutter", true, false, null)));
    }

    @Test void aTurbineIsFoundAmongTheCells() {
        assertTrue(Shop.hasTurbine(pattern("cruiser_cutter", true, false, null), TURBINE));
        assertFalse(Shop.hasTurbine(pattern("cruiser_cutter_steam", false, false, CUTTER), TURBINE));
    }

    @Test void theShopEntryNamesTheTwinWhileTheTurbineOriginalIsHidden() {
        ShipPattern original = pattern("cruiser_cutter", true, true, null), twin = pattern("cruiser_cutter_steam", false, true, CUTTER);
        assertEquals(twin, Shop.shown(original, Optional.of(twin), TURBINE, false), "no fuel oil: the entry shows the twin");
        assertEquals(original, Shop.shown(original, Optional.of(twin), TURBINE, true), "with fuel oil: the original");
        assertEquals(original, Shop.shown(original, Optional.empty(), TURBINE, false), "no twin loaded: the original");
        ShipPattern plain = pattern("plain", false, true, null);
        assertEquals(plain, Shop.shown(plain, Optional.of(twin), TURBINE, false), "a design without turbine controls is unchanged");
        assertEquals(twin, Shop.shown(twin, Optional.empty(), TURBINE, false));
        assertEquals(CUTTER, original.unlockId(), "what is bought stays the original's id");
    }

    @Test void visibleSwapsATurbineDesignForItsTwin() {
        ShipPattern original = pattern("cruiser_cutter", true, false, null), twin = pattern("cruiser_cutter_steam", false, false, CUTTER);
        Set<ResourceLocation> none = Set.of();
        assertTrue(Shop.visible(none, original, TURBINE, true));
        assertFalse(Shop.visible(none, twin, TURBINE, true));
        assertFalse(Shop.visible(none, original, TURBINE, false));
        assertTrue(Shop.visible(none, twin, TURBINE, false));
        ShipPattern plain = pattern("brig_freighter", false, false, null);
        assertTrue(Shop.visible(none, plain, TURBINE, true));
        assertTrue(Shop.visible(none, plain, TURBINE, false));
    }

    @Test void aShopOnlyTwinFollowsItsOriginalsUnlock() {
        ShipPattern twin = pattern("cruiser_cutter_steam", false, true, CUTTER);
        assertFalse(Shop.visible(Set.of(), twin, TURBINE, false), "locked until the original is bought");
        assertTrue(Shop.visible(Set.of(CUTTER), twin, TURBINE, false), "buying the original unlocks its twin");
        assertFalse(Shop.visible(Set.of(twin.id()), twin, TURBINE, false), "the twin's own id unlocks nothing");
        ShipPattern original = pattern("cruiser_cutter", true, true, null);
        assertTrue(Shop.visible(Set.of(CUTTER), original, TURBINE, true));
        assertFalse(Shop.visible(Set.of(), original, TURBINE, true));
    }
}
