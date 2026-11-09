package dev.skydock.block;

import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DockShipNameTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void aDockKeepsItsNameAndAnOldDockLoadsUnnamed() {
        CompoundTag tag = new CompoundTag(); DockBlockEntity.writeName(tag, "Kestrel");
        assertEquals("Kestrel", tag.getString("ShipName")); assertEquals("Kestrel", DockBlockEntity.readName(tag));
        assertEquals("", DockBlockEntity.readName(new CompoundTag()), "a dock saved before names");
        CompoundTag unnamed = new CompoundTag(); DockBlockEntity.writeName(unnamed, ""); assertFalse(unnamed.contains("ShipName"));
    }
}
