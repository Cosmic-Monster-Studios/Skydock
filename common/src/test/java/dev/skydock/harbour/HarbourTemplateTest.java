package dev.skydock.harbour;

import com.google.gson.JsonParser;
import dev.skydock.cargo.CargoService;
import dev.skydock.ship.Moorings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** The generated sky harbour template: its services, pad, palette and lighting against the harbour's rules. */
class HarbourTemplateTest {
    private static final String RES = "src/main/resources/";
    private static CompoundTag template;
    private static int[] size;
    private static final Map<BlockPos, String> names = new HashMap<>();
    private static final Map<BlockPos, CompoundTag> blocks = new HashMap<>();
    private static ListTag palette;

    @BeforeAll static void read() throws Exception {
        template = NbtIo.readCompressed(Path.of(RES + "data/skydock/structure/sky_harbour/harbour.nbt"), NbtAccounter.unlimitedHeap());
        ListTag s = template.getList("size", Tag.TAG_INT); size = new int[] {s.getInt(0), s.getInt(1), s.getInt(2)};
        palette = template.getList("palette", Tag.TAG_COMPOUND);
        for (Tag t : template.getList("blocks", Tag.TAG_COMPOUND)) {
            CompoundTag b = (CompoundTag) t; BlockPos p = pos(b);
            names.put(p, palette.getCompound(b.getInt("state")).getString("Name")); blocks.put(p, b);
        }
    }

    private static BlockPos pos(CompoundTag block) { ListTag p = block.getList("pos", Tag.TAG_INT); return new BlockPos(p.getInt(0), p.getInt(1), p.getInt(2)); }
    private static String at(BlockPos pos) { return names.getOrDefault(pos, "minecraft:air"); }
    private static List<BlockPos> all(String name) {
        return names.entrySet().stream().filter(e -> e.getValue().equals(name)).map(Map.Entry::getKey)
                .sorted(Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingInt(BlockPos::getZ).thenComparingInt(BlockPos::getX)).toList();
    }
    private static CompoundTag only(String name) { List<BlockPos> found = all(name); assertEquals(1, found.size(), name); return blocks.get(found.getFirst()); }
    private static CompoundTag properties(CompoundTag block) { return palette.getCompound(block.getInt("state")).getCompound("Properties"); }
    private static BlockPos offset(CompoundTag block) { int[] o = block.getCompound("nbt").getIntArray("PadOffset"); return new BlockPos(o[0], o[1], o[2]); }
    private static BlockPos padTopCentre() { CompoundTag master = only("skydock:harbour_master"); return pos(master).offset(offset(master)); }
    private static int bedHeads() {
        int heads = 0;
        for (Map.Entry<BlockPos, String> e : names.entrySet())
            if (e.getValue().endsWith("_bed") && properties(blocks.get(e.getKey())).getString("part").equals("head")) heads++;
        return heads;
    }
    private static Set<String> paletteNames() { Set<String> out = new TreeSet<>(); for (Tag t : palette) out.add(((CompoundTag) t).getString("Name")); return out; }
    private static List<String> tagValues(String tag) throws Exception {
        List<String> out = new ArrayList<>();
        JsonParser.parseString(Files.readString(Path.of(RES + "data/skydock/tags/block/" + tag + ".json"))).getAsJsonObject().getAsJsonArray("values").forEach(v -> out.add(v.getAsString()));
        return out;
    }

    @Test void theHarbourMasterFacesItsPadAndNeverSpawnsVillagers() {
        CompoundTag master = only("skydock:harbour_master"); BlockPos at = pos(master), pad = at.offset(offset(master));
        assertEquals("north", properties(master).getString("facing")); assertEquals("skydock:cargo_terminal", master.getCompound("nbt").getString("id"));
        assertTrue(master.getCompound("nbt").getBoolean("Harbour")); assertEquals(HarbourStructure.UNDERSIDE + 1, at.getY());
        assertEquals(HarbourStructure.UNDERSIDE + 1, pad.getY(), "PadOffset names the pad's top centre");
        assertTrue(template.getList("entities", Tag.TAG_COMPOUND).isEmpty(), "no villagers or mobs come with it");
    }
    @Test void theMasterStandsWhereAPredictedHarbourIsStored() {
        // kindOf reads an unregistered destination at STAND_Y as a harbour, so the generated master must stand exactly there.
        assertEquals(HarbourStructure.STAND_Y, HarbourStructure.BOTTOM_Y + pos(only("skydock:harbour_master")).getY());
    }
    @Test void thePadIsSeventeenSquareWithClearSkyAbove() {
        BlockPos pad = padTopCentre(); String border = at(pad.offset(8, -1, 8));
        for (int dx = -8; dx <= 8; dx++) for (int dz = -8; dz <= 8; dz++) {
            String floor = at(pad.offset(dx, -1, dz));
            assertNotEquals("minecraft:air", floor, "pad floor " + dx + " " + dz);
            if (Math.abs(dx) == 8 || Math.abs(dz) == 8) assertEquals(border, floor, "painted border " + dx + " " + dz);
            else assertNotEquals(border, floor, "PadOffset names the pad's centre, so the border ring lies 8 out: " + dx + " " + dz);
            for (int y = pad.getY(); y < size[1]; y++) assertEquals("minecraft:air", at(new BlockPos(pad.getX() + dx, y, pad.getZ() + dz)), "sky over the pad");
        }
    }
    @Test void thePaletteIsVanillaBrassLanternsAndHarbourBlocks() {
        Set<String> ours = Set.of("skydock:brass_lantern", "skydock:harbour_master", "skydock:harbour_mooring_post", "skydock:fuel_pump", "skydock:repair_gantry", "skydock:harbour_beacon", "skydock:harbour_balloon");
        for (String name : paletteNames()) assertTrue(name.startsWith("minecraft:") || ours.contains(name), name);
    }
    @Test void theMasterStaysWithinSiteMatchOfItsPredictedChunkInEveryTurn() {
        BlockPos m = pos(only("skydock:harbour_master"));
        assertTrue(Math.hypot(m.getX(), m.getZ()) + Math.hypot(8, 8) <= CargoService.SITE_MATCH);
        assertTrue(size[0] - 1 <= HarbourStructure.FOOTPRINT && size[2] - 1 <= HarbourStructure.FOOTPRINT, "the terrain test covers the whole template");
    }
    @Test void itHoldsTheServicesAndNoLift() throws Exception {
        assertEquals(4, all("skydock:harbour_mooring_post").size()); assertEquals(2, all("skydock:fuel_pump").size());
        assertEquals(1, all("skydock:repair_gantry").size()); assertEquals(1, all("skydock:harbour_beacon").size());
        assertEquals(4, bedHeads()); assertFalse(all("skydock:harbour_balloon").isEmpty());
        for (BlockPos post : all("skydock:harbour_mooring_post")) assertEquals(HarbourStructure.UNDERSIDE + 1, post.getY());
        Set<String> lift = new HashSet<>(tagValues("lift_cells")); lift.addAll(tagValues("envelopes")); lift.add("skydock:aether_envelope");
        for (String name : paletteNames()) assertFalse(lift.contains(name), name + " would make the harbour a mine of lift");
    }
    @Test void everyBerthReachesTheGantryAndAPump() {
        double reach = HarbourFees.SERVICE_RANGE - Moorings.POST_RANGE; BlockPos gantry = all("skydock:repair_gantry").getFirst();
        for (BlockPos post : all("skydock:harbour_mooring_post")) {
            assertTrue(Math.sqrt(post.distSqr(gantry)) <= reach, "gantry from " + post);
            assertTrue(all("skydock:fuel_pump").stream().anyMatch(p -> Math.sqrt(post.distSqr(p)) <= reach), "pump from " + post);
        }
    }
    @Test void everyBerthIsInDeliveryRangeOfThePad() {
        // A hull cell within POST_RANGE of a post puts the hull's near side that close; delivery measures from there (Task 10).
        for (BlockPos post : all("skydock:harbour_mooring_post"))
            assertTrue(Math.sqrt(post.distSqr(padTopCentre())) + Moorings.POST_RANGE <= HarbourFees.DELIVERY_RANGE, "pad from " + post);
    }
    @Test void noStandingSpotIsDarkEnoughForMonsters() {
        Map<String, Integer> sources = Map.of("skydock:brass_lantern", 12, "minecraft:lantern", 15, "minecraft:sea_lantern", 15, "minecraft:glowstone", 15, "skydock:harbour_beacon", 15);
        // Block light, flooded as the game does: one level lower per step, through air (absent cells too) and light sources only; every other block is opaque.
        Map<BlockPos, Integer> light = new HashMap<>(); ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        names.forEach((p, n) -> { if (sources.containsKey(n)) { light.put(p, sources.get(n)); queue.add(p); } });
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll(); int next = light.get(p) - 1; if (next <= 0) continue;
            for (Direction d : Direction.values()) {
                BlockPos q = p.relative(d);
                // The sky above the template is open air in the world, so light spreads up out of it too.
                boolean inside = q.getX() >= 0 && q.getY() >= 0 && q.getZ() >= 0 && q.getX() < size[0] && q.getY() < size[1] + 2 && q.getZ() < size[2];
                if (!inside || !(at(q).equals("minecraft:air") || sources.containsKey(at(q))) || light.getOrDefault(q, 0) >= next) continue;
                light.put(q, next); queue.add(q);
            }
        }
        for (BlockPos c : names.keySet()) {
            // Cells above the template count as air; balloons never let a monster spawn on them (HarbourBlocksTest).
            if (at(c).equals("minecraft:air") || sources.containsKey(at(c)) || at(c).equals("skydock:harbour_balloon") || !at(c.above()).equals("minecraft:air") || !at(c.above(2)).equals("minecraft:air")) continue;
            assertTrue(light.getOrDefault(c.above(), 0) >= 1, "dark spot above " + c);
        }
    }
    @Test void templateIsForThisVersion() { assertEquals(3955, template.getInt("DataVersion")); }
}
