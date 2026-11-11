package dev.skydock.cargo;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import dev.skydock.Skydock;
import java.util.*;

/** Finds terminals to deliver to, and outposts and harbours the structure placements predict. */
public final class TerminalSites {
    public static final ResourceKey<Structure> STRUCTURE = ResourceKey.create(Registries.STRUCTURE, Skydock.id("cargo_outpost"));
    public static final ResourceKey<StructureSet> STRUCTURE_SET = ResourceKey.create(Registries.STRUCTURE_SET, Skydock.id("cargo_outposts"));
    public static final ResourceKey<Structure> HARBOUR_STRUCTURE = ResourceKey.create(Registries.STRUCTURE, Skydock.id("sky_harbour"));
    public static final ResourceKey<StructureSet> HARBOUR_SET = ResourceKey.create(Registries.STRUCTURE_SET, Skydock.id("sky_harbours"));
    /**
     * A kind of terminal site the walk predicts: its structure, its set, and the height its terminal is predicted at
     * ({@link Integer#MIN_VALUE} for the level's sea level).
     */
    public record Site(CargoSavedData.TerminalKind kind, ResourceKey<Structure> structure, ResourceKey<StructureSet> set, int fixedY) {}
    public static final Site OUTPOST_SITE = new Site(CargoSavedData.TerminalKind.OUTPOST, STRUCTURE, STRUCTURE_SET, Integer.MIN_VALUE);
    // STAND_Y is a constant javac inlines, so loading this class never initialises the harbour's Structure subclass.
    public static final Site HARBOUR_SITE = new Site(CargoSavedData.TerminalKind.HARBOUR, HARBOUR_STRUCTURE, HARBOUR_SET, dev.skydock.harbour.HarbourStructure.STAND_Y);
    /** Every kind of site a terminal's walk covers. */
    public static final List<Site> SITES = List.of(OUTPOST_SITE, HARBOUR_SITE);
    private static final int MAX_REGIONS = 4096;
    /** Walk results, cleared when a terminal is registered or removed and when the server stops. */
    public static final SiteCache CACHE = new SiteCache();
    private TerminalSites() {}

    /**
     * Terminals of every {@linkplain #SITES kind} whose horizontal distance from {@code from} is within {@code [min, max]}; predicted sites
     * are recorded as ungenerated terminals. A predicted site within {@link CargoService#SITE_MATCH} of a generated terminal of its kind is
     * that terminal's own structure, and one that near a {@linkplain CargoSavedData#retired retired} terminal of its kind is a structure whose
     * terminal was destroyed, so neither is recorded or returned. Nothing of a kind is predicted unless the world generates structures and its
     * generator places that kind's structure, as {@code /locate} would find it; where it places none, only generated terminals of that kind are
     * returned and the dimension's recorded predictions of it are dropped. The walk is remembered in {@link #CACHE} for up to a day.
     */
    public static List<GlobalPos> near(ServerLevel level, BlockPos from, int min, int max) {
        return CACHE.get(GlobalPos.of(level.dimension(), from), min, max, level.getServer().overworld().getGameTime(), () -> walk(level, from, min, max, SITES));
    }
    /** As {@link #near(ServerLevel, BlockPos, int, int)}, for one kind of site only, and not cached. */
    public static List<GlobalPos> near(ServerLevel level, BlockPos from, int min, int max, Site site) { return walk(level, from, min, max, List.of(site)); }
    public static void stopped(MinecraftServer server) { CACHE.clear(); }

    /** The height a site of this kind is predicted at: its fixed height, or the level's sea level. */
    public static int predictedY(Site site, int seaLevel) { return site.fixedY() == Integer.MIN_VALUE ? seaLevel : site.fixedY(); }

    private static List<GlobalPos> walk(ServerLevel level, BlockPos from, int min, int max, List<Site> sites) {
        CargoSavedData data = CargoSavedData.get(level.getServer());
        boolean generate = level.getServer().getWorldData().worldGenOptions().generateStructures();
        Map<Site, Holder.Reference<Structure>> structures = new LinkedHashMap<>();
        Map<Site, RandomSpreadStructurePlacement> placements = new LinkedHashMap<>();
        for (Site site : sites) {
            Optional<Holder.Reference<Structure>> structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolder(site.structure());
            RandomSpreadStructurePlacement placement = structure.isEmpty() ? null
                    : placement(generate, level.getChunkSource().getGeneratorState().getPlacementsForStructure(structure.get()));
            // Predictions recorded before (another generator, or structures since turned off) name structures that will never generate here.
            if (placement == null) dropPredicted(data, level.dimension(), site.kind());
            else { structures.put(site, structure.get()); placements.put(site, placement); }
        }
        Map<GlobalPos, CargoSavedData.Terminal> found = known(data, level.dimension(), from, min, max, sites);
        boolean added = false;
        for (Map.Entry<Site, RandomSpreadStructurePlacement> e : placements.entrySet()) {
            Site site = e.getKey(); RandomSpreadStructurePlacement placement = e.getValue();
            for (ChunkPos chunk : predicted(level, placement, from, min, max)) {
                BlockPos centre = middle(chunk, predictedY(site, level.getSeaLevel()));
                GlobalPos pos = GlobalPos.of(level.dimension(), centre);
                if (found.containsKey(pos) || data.terminals.containsKey(pos) || !inBand(from, centre, min, max)
                        || shadowed(data.terminals.values(), pos, site.kind()) || retired(data.retired, pos, site.kind())) continue;
                if (level.structureManager().checkStructurePresence(chunk, structures.get(site).value(), placement, false) == StructureCheckResult.START_NOT_PRESENT) continue;
                CargoSavedData.Terminal terminal = new CargoSavedData.Terminal(pos, centre, false, site.kind());
                data.terminals.put(pos, terminal); found.put(pos, terminal); added = true;
            }
        }
        if (added) data.setDirty();
        return new ArrayList<>(found.keySet());
    }

    /**
     * The recorded terminals in {@code dimension} within {@code [min, max]} of {@code from} whose kind is one of {@code sites}' kinds: every
     * generated one, and each predicted one that is neither {@linkplain #shadowed shadowed} nor {@linkplain #retired retired} for its kind.
     */
    static Map<GlobalPos, CargoSavedData.Terminal> known(CargoSavedData data, ResourceKey<Level> dimension, BlockPos from, int min, int max, List<Site> sites) {
        Set<CargoSavedData.TerminalKind> kinds = EnumSet.noneOf(CargoSavedData.TerminalKind.class);
        for (Site site : sites) kinds.add(site.kind());
        Map<GlobalPos, CargoSavedData.Terminal> found = new LinkedHashMap<>();
        for (CargoSavedData.Terminal t : data.terminals.values())
            if (kinds.contains(t.kind()) && t.pos().dimension().equals(dimension) && inBand(from, t.pos().pos(), min, max)
                    && (t.generated() || !shadowed(data.terminals.values(), t.pos(), t.kind()) && !retired(data.retired, t.pos(), t.kind()))) found.put(t.pos(), t);
        return found;
    }

    /** Drops every recorded ungenerated (predicted) terminal of this kind in {@code dimension}, dirtying the data if any went; returns whether any did. */
    static boolean dropPredicted(CargoSavedData data, ResourceKey<Level> dimension, CargoSavedData.TerminalKind kind) {
        boolean dropped = data.terminals.values().removeIf(t -> !t.generated() && t.kind() == kind && t.pos().dimension().equals(dimension));
        if (dropped) data.setDirty();
        return dropped;
    }

    /**
     * The placement this level's generator actually uses for a structure, or null when it places none (a Superflat or custom generator without
     * our structure set, or "Generate structures" off), so no site is predicted there.
     */
    static RandomSpreadStructurePlacement placement(boolean generateStructures, List<StructurePlacement> placements) {
        if (!generateStructures) return null;
        for (StructurePlacement p : placements) if (p instanceof RandomSpreadStructurePlacement spread) return spread;
        return null;
    }

    private static List<ChunkPos> predicted(ServerLevel level, RandomSpreadStructurePlacement placement, BlockPos from, int min, int max) {
        return candidateChunks(level.getChunkSource().getGeneratorState().getLevelSeed(), placement, from, min, max);
    }

    /**
     * The chunk each placement region would start a structure in, for the regions reaching {@code max} blocks of {@code from}, kept when its middle is within {@code [min, max]} horizontally; nearest first.
     * {@link RandomSpreadStructurePlacement#getPotentialStructureChunk} takes the coordinates of any chunk in a region, as vanilla's locate passes them, not the region's index.
     * At most {@link #MAX_REGIONS} regions are walked, in a square around the region holding {@code from}, so a cap keeps the closest sites.
     */
    public static List<ChunkPos> candidateChunks(long seed, RandomSpreadStructurePlacement placement, BlockPos from, int min, int max) {
        int spacing = placement.spacing(), reach = ((int) Math.sqrt(MAX_REGIONS) - 1) / 2;
        int cx = Math.floorDiv(from.getX() >> 4, spacing), cz = Math.floorDiv(from.getZ() >> 4, spacing);
        int minRx = Math.max(cx - reach, Math.floorDiv((from.getX() - max) >> 4, spacing)), maxRx = Math.min(cx + reach, Math.floorDiv((from.getX() + max) >> 4, spacing));
        int minRz = Math.max(cz - reach, Math.floorDiv((from.getZ() - max) >> 4, spacing)), maxRz = Math.min(cz + reach, Math.floorDiv((from.getZ() + max) >> 4, spacing));
        List<ChunkPos> out = new ArrayList<>();
        for (int rx = minRx; rx <= maxRx; rx++)
            for (int rz = minRz; rz <= maxRz; rz++) {
                ChunkPos chunk = placement.getPotentialStructureChunk(seed, rx * spacing, rz * spacing);
                if (inBand(from, middle(chunk, from.getY()), min, max)) out.add(chunk);
            }
        out.sort(Comparator.comparingDouble(chunk -> Offers.distance(from, middle(chunk, from.getY()))));
        return out;
    }
    private static BlockPos middle(ChunkPos chunk, int y) { return new BlockPos(chunk.getMiddleBlockX(), y, chunk.getMiddleBlockZ()); }

    /** Whether a generated terminal of this kind stands within {@link CargoService#SITE_MATCH} blocks horizontally of {@code site} in its dimension. */
    public static boolean shadowed(Collection<CargoSavedData.Terminal> terminals, GlobalPos site, CargoSavedData.TerminalKind kind) {
        for (CargoSavedData.Terminal t : terminals) if (t.generated() && t.kind() == kind && t.pos().dimension().equals(site.dimension()) && Offers.distance(t.pos().pos(), site.pos()) <= CargoService.SITE_MATCH) return true;
        return false;
    }

    /** Whether {@code site} lies within {@link CargoService#SITE_MATCH} blocks horizontally of a retired terminal of this kind in its dimension. */
    public static boolean retired(Collection<CargoSavedData.RetiredSite> retired, GlobalPos site, CargoSavedData.TerminalKind kind) {
        for (CargoSavedData.RetiredSite r : retired)
            if (r.kind() == kind && r.pos().dimension().equals(site.dimension()) && Offers.distance(r.pos().pos(), site.pos()) <= CargoService.SITE_MATCH) return true;
        return false;
    }

    private static boolean inBand(BlockPos from, BlockPos to, int min, int max) { double d = Offers.distance(from, to); return d >= min && d <= max; }
}
