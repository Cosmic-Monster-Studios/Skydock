package dev.skydock.chart;

import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class ChartIndexTest {
    static List<UUID> ids(int n) { return java.util.stream.IntStream.range(0, n).mapToObj(i -> new UUID(7, i)).toList(); }
    @Test void the129thChartDropsTheLeastRecentlyUsed() {
        ChartIndex index = new ChartIndex(); List<UUID> ids = ids(129);
        for (int i = 0; i < 128; i++) assertEquals(Optional.empty(), index.touch(ids.get(i), 100 + i));
        index.touch(ids.get(0), 1000);             // used again: now the newest
        assertEquals(Optional.of(ids.get(1)), index.touch(ids.get(128), 1001));
        assertEquals(ChartTiles.MAX_CHARTS, index.size()); assertTrue(index.contains(ids.get(0))); assertFalse(index.contains(ids.get(1)));
    }
    @Test void equalTimesDropTheEarliestRecorded() {
        ChartIndex index = new ChartIndex(); List<UUID> ids = ids(129);
        for (UUID id : ids.subList(0, 128)) index.touch(id, 5);
        assertEquals(Optional.of(ids.get(0)), index.touch(ids.get(128), 5));
    }
    @Test void theIndexRoundTripsAndSkipsBadEntries() {
        ChartIndex index = new ChartIndex(); ids(3).forEach(id -> index.touch(id, id.getLeastSignificantBits()));
        CompoundTag saved = index.save(new CompoundTag(), RegistryAccess.EMPTY);
        assertEquals(saved, ChartIndex.load(saved, RegistryAccess.EMPTY).save(new CompoundTag(), RegistryAccess.EMPTY));
        ListTag many = new ListTag(); many.add(new CompoundTag());   // no Id: skipped
        for (UUID id : ids(130)) { CompoundTag e = new CompoundTag(); e.putUUID("Id", id); e.putLong("Used", id.getLeastSignificantBits()); many.add(e); }
        CompoundTag tag = new CompoundTag(); tag.put("Charts", many);
        ChartIndex back = ChartIndex.load(tag, RegistryAccess.EMPTY);
        assertEquals(128, back.size()); assertFalse(back.contains(ids(2).get(0))); assertTrue(back.contains(ids(130).get(129)));
    }
    @Test void aDroppedChartIsForgottenUntilItIsUsedAgain() {
        ChartIndex index = new ChartIndex(); List<UUID> ids = ids(129);
        for (int i = 0; i < 129; i++) index.touch(ids.get(i), i);
        assertEquals(Set.of(ids.get(0)), index.forgotten());
        assertEquals(Set.of(ids.get(0)), ChartIndex.load(index.save(new CompoundTag(), RegistryAccess.EMPTY), RegistryAccess.EMPTY).forgotten());
        index.touch(ids.get(0), 500);   // a table still names it: it starts again, and its file is not deleted
        assertEquals(Set.of(ids.get(1)), index.forgotten());
        assertFalse(new ChartIndex().save(new CompoundTag(), RegistryAccess.EMPTY).contains("Forgotten"));
    }
    @Test void chartsPastTheCapAtLoadAreForgottenAndSwept() throws java.io.IOException {
        ListTag many = new ListTag();
        for (UUID id : ids(130)) { CompoundTag e = new CompoundTag(); e.putUUID("Id", id); e.putLong("Used", id.getLeastSignificantBits()); many.add(e); }
        CompoundTag tag = new CompoundTag(); tag.put("Charts", many);
        ChartIndex back = ChartIndex.load(tag, RegistryAccess.EMPTY);
        assertEquals(Set.of(ids(2).get(0), ids(2).get(1)), back.forgotten());
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("charts");
        for (UUID id : ids(3)) java.nio.file.Files.writeString(dir.resolve(ChartData.PREFIX + id + ".dat"), "x");
        back.sweepFiles(dir);
        assertTrue(back.forgotten().isEmpty());
        assertFalse(java.nio.file.Files.exists(dir.resolve(ChartData.PREFIX + ids(3).get(0) + ".dat")));
        assertFalse(java.nio.file.Files.exists(dir.resolve(ChartData.PREFIX + ids(3).get(1) + ".dat")));
        assertTrue(java.nio.file.Files.exists(dir.resolve(ChartData.PREFIX + ids(3).get(2) + ".dat")));
    }
}
