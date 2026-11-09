package dev.skydock.client;

import dev.skydock.network.DockNetwork;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DockNameTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    @AfterEach void clear() { DockView.clear(); }

    @Test void aRenameIsNeverDroppedForAStaleRevision() {
        assertFalse(DockNetwork.revisionGuarded(DockNetwork.NAME), "an assembly moves the revision every few ticks");
        assertFalse(DockNetwork.revisionGuarded(DockNetwork.REQUEST));
        assertTrue(DockNetwork.revisionGuarded(DockNetwork.SELECT)); assertTrue(DockNetwork.revisionGuarded(DockNetwork.LAUNCH));
    }
    @Test void theSnapshotCarriesTheShipName() {
        CompoundTag data = new CompoundTag(); data.putInt("Container", 3); data.putLong("Dock", new BlockPos(1, 64, 2).asLong());
        data.putString("ShipName", "Kestrel"); DockView.receive(data);
        assertEquals("Kestrel", DockView.get(3, new BlockPos(1, 64, 2)).shipName());
        data.remove("ShipName"); DockView.receive(data);
        assertEquals("", DockView.get(3, new BlockPos(1, 64, 2)).shipName(), "an unnamed dock");
    }
    @Test void typingANameKeepsHotkeysInTheField() {
        assertTrue(NameEntry.captures(true, 69), "E would close the screen");
        assertTrue(NameEntry.captures(true, 82), "R would reset the preview");
        assertFalse(NameEntry.captures(true, 256), "Escape still closes");
        assertFalse(NameEntry.captures(false, 69), "unfocused, keys work as before");
    }
}
