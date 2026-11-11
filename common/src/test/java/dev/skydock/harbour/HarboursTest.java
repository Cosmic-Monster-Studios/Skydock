package dev.skydock.harbour;

import dev.skydock.cargo.CargoSavedData;
import dev.skydock.cargo.CargoSavedData.TerminalKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class HarboursTest {
    private static GlobalPos at(int x) { return GlobalPos.of(Level.OVERWORLD, new BlockPos(x, HarbourStructure.STAND_Y, 0)); }
    private static CargoSavedData.Terminal harbour(int x, boolean generated) { return new CargoSavedData.Terminal(at(x), at(x).pos(), generated, TerminalKind.HARBOUR); }

    @Test void syncListsTheSixteenNearestKnownHarboursWithin6000() {
        List<CargoSavedData.Terminal> t = new ArrayList<>();
        for (int i = 1; i <= 20; i++) t.add(harbour(i * 300, true));   // 300 .. 6000
        t.add(harbour(6001, true)); t.add(new CargoSavedData.Terminal(at(100), BlockPos.ZERO, true)); // too far; an outpost
        t.add(new CargoSavedData.Terminal(GlobalPos.of(Level.NETHER, new BlockPos(50, 233, 0)), BlockPos.ZERO, true, TerminalKind.HARBOUR));
        t.add(harbour(320, false)); // a stale prediction beside the generated harbour at 300
        List<CargoSavedData.Terminal> got = Harbours.nearest(t, at(0), Harbours.SYNC_RADIUS, Harbours.SYNC_LIMIT);
        assertEquals(16, got.size()); assertEquals(at(300), got.getFirst().pos()); assertEquals(at(4800), got.getLast().pos());
        assertTrue(got.stream().allMatch(h -> h.kind() == TerminalKind.HARBOUR && h.generated()));
        CompoundTag line = Harbours.syncList(t, at(0)).getCompound(0);
        assertEquals(at(300), GlobalPos.CODEC.parse(NbtOps.INSTANCE, line.get("Pos")).getOrThrow()); assertEquals(at(300).pos().asLong(), line.getLong("Pad"));
        assertFalse(line.contains("Predicted"), "written only when true");
    }
    @Test void anUnshadowedPredictionSyncsAsPredicted() {
        CompoundTag line = Harbours.syncList(List.of(harbour(5000, false)), at(0)).getCompound(0);
        assertTrue(line.getBoolean("Predicted")); assertEquals(at(5000), GlobalPos.CODEC.parse(NbtOps.INSTANCE, line.get("Pos")).getOrThrow());
    }
    @Test void aListLeftBehindIsResent() {
        assertFalse(Harbours.resyncDue(at(0), at(999))); assertTrue(Harbours.resyncDue(at(0), at(1000)));
        assertFalse(Harbours.resyncDue(at(0), GlobalPos.of(Level.OVERWORLD, new BlockPos(0, 64, 999))), "height does not count");
        assertTrue(Harbours.resyncDue(at(0), GlobalPos.of(Level.NETHER, BlockPos.ZERO))); assertTrue(Harbours.resyncDue(null, at(0)), "never listed");
    }
    @Test void safeWaterReachesExactly512BlocksFromAKnownHarbour() {
        List<CargoSavedData.Terminal> t = List.of(harbour(512, false), new CargoSavedData.Terminal(at(10), BlockPos.ZERO, true));
        assertTrue(Harbours.within(t, at(0), 512), "a predicted harbour is known too");
        assertFalse(Harbours.within(t, at(-1), 512)); assertFalse(Harbours.within(t, GlobalPos.of(Level.NETHER, new BlockPos(512, 64, 0)), 512));
        assertTrue(Harbours.within(t, GlobalPos.of(Level.OVERWORLD, new BlockPos(0, 64, 0)), 512), "measured horizontally: a pirate far below is still in safe water");
        assertFalse(Harbours.within(List.of(new CargoSavedData.Terminal(at(10), BlockPos.ZERO, true)), at(0), 512), "an outpost is not safe water");
    }
}
