package dev.skydock.part;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** A nameplate keeps its ship's name cleaned, saves it, and always sends it, even when cleared. */
class NameplateBlockEntityTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static NameplateBlockEntity plate() { return new NameplateBlockEntity(BlockEntityType.SIGN, BlockPos.ZERO, Blocks.OAK_WALL_SIGN.defaultBlockState()); }

    @Test void aNewPlateIsUnnamed() { assertEquals("", plate().shipName()); }
    @Test void aNameIsCleanedOfCodes() {
        NameplateBlockEntity plate = plate();
        plate.setShipName("§cKestrel");
        assertEquals("Kestrel", plate.shipName());
    }
    @Test void theNameSurvivesASaveAndLoad() {
        NameplateBlockEntity plate = plate();
        plate.setShipName("The Grim Albatross");
        CompoundTag tag = plate.saveWithoutMetadata(RegistryAccess.EMPTY);
        assertEquals("The Grim Albatross", tag.getString("ShipName"));
        NameplateBlockEntity loaded = plate();
        loaded.loadWithComponents(tag, RegistryAccess.EMPTY);
        assertEquals("The Grim Albatross", loaded.shipName());
    }
    @Test void anUnnamedPlateSavesNoName() { assertFalse(plate().saveWithoutMetadata(RegistryAccess.EMPTY).contains("ShipName")); }
    @Test void theUpdateTagHoldsOnlyTheName() {
        NameplateBlockEntity plate = plate();
        plate.setShipName("Kestrel");
        CompoundTag tag = plate.getUpdateTag(RegistryAccess.EMPTY);
        assertEquals(java.util.Set.of("ShipName"), tag.getAllKeys());
        assertEquals("Kestrel", tag.getString("ShipName"));
    }
    /** An empty update tag is dropped unread by the client, so a cleared name must still send its key. */
    @Test void aClearedNameStillSendsItsKey() {
        NameplateBlockEntity plate = plate();
        plate.setShipName("Kestrel");
        plate.setShipName("");
        CompoundTag tag = plate.getUpdateTag(RegistryAccess.EMPTY);
        assertFalse(tag.isEmpty());
        assertEquals("", tag.getString("ShipName"));
        NameplateBlockEntity client = plate();
        client.setShipName("Kestrel");
        client.loadWithComponents(tag, RegistryAccess.EMPTY);
        assertEquals("", client.shipName());
    }
}
