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

/** Finds terminals to deliver to: those already known, plus outposts the structure placement predicts. */
public final class TerminalSites {
    public static final ResourceKey<Structure> STRUCTURE = ResourceKey.create(Registries.STRUCTURE, Skydock.id("cargo_outpost"));
    public static final ResourceKey<StructureSet> STRUCTURE_SET = ResourceKey.create(Registries.STRUCTURE_SET, Skydock.id("cargo_outposts"));
    private static final int MAX_REGIONS = 4096;
    /** Walk results, cleared when a terminal is registered or removed and when the server stops. */
    public static final SiteCache CACHE = new SiteCache();
    private TerminalSites() {}

    /**
     * Terminals whose horizontal distance from {@code from} is within {@code [min, max]}; predicted sites are recorded as ungenerated terminals.
     * A predicted site within {@link CargoService#SITE_MATCH} of a generated terminal is that terminal's own outpost, and one that near a
     * {@linkplain CargoSavedData#retired retired} terminal is an outpost whose terminal was destroyed, so neither is recorded or returned.
     * Nothing is predicted unless the world generates structures and its generator places outposts, as {@code /locate} would find them;
     * where it places none, only generated terminals are returned and the dimension's recorded predictions are dropped.
     * The walk is remembered in {@link #CACHE} for up to a day.
     */
    public static List<GlobalPos> near(ServerLevel level, BlockPos from, int min, int max) {
        return CACHE.get(GlobalPos.of(level.dimension(), from), min, max, level.getServer().overworld().getGameTime(), () -> walk(level, from, min, max));
    }
    public static void stopped(MinecraftServer server) { CACHE.clear(); }

    private static List<GlobalPos> walk(ServerLevel level, BlockPos from, int min, int max) {
        CargoSavedData data = CargoSavedData.get(level.getServer());
        Optional<Holder.Reference<Structure>> structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolder(STRUCTURE);
        RandomSpreadStructurePlacement placement = structure.isEmpty() ? null
                : placement(level.getServer().getWorldData().worldGenOptions().generateStructures(), level.getChunkSource().getGeneratorState().getPlacementsForStructure(structure.get()));
        // Predictions recorded before (another generator, or structures since turned off) name outposts that will never generate here.
        if (placement == null) dropPredicted(data, level.dimension(), CargoSavedData.TerminalKind.OUTPOST);
        Map<GlobalPos, CargoSavedData.Terminal> found = new LinkedHashMap<>();
        for (CargoSavedData.Terminal t : data.terminals.values())
            if (t.pos().dimension().equals(level.dimension()) && inBand(from, t.pos().pos(), min, max) && (t.generated() || !shadowed(data.terminals.values(), t.pos(), t.kind()) && !retired(data.retired, t.pos(), t.kind()))) found.put(t.pos(), t);
        if (placement != null) {
            boolean added = false;
            for (ChunkPos chunk : predicted(level, placement, from, min, max)) {
                BlockPos centre = middle(chunk, level.getSeaLevel());
                GlobalPos pos = GlobalPos.of(level.dimension(), centre);
                if (found.containsKey(pos) || data.terminals.containsKey(pos) || !inBand(from, centre, min, max) || shadowed(data.terminals.values(), pos, CargoSavedData.TerminalKind.OUTPOST) || retired(data.retired, pos, CargoSavedData.TerminalKind.OUTPOST)) continue;
                if (level.structureManager().checkStructurePresence(chunk, structure.get().value(), placement, false) == StructureCheckResult.START_NOT_PRESENT) continue;
                CargoSavedData.Terminal site = new CargoSavedData.Terminal(pos, centre, false);
                data.terminals.put(pos, site); found.put(pos, site); added = true;
            }
            if (added) data.setDirty();
        }
        return new ArrayList<>(found.keySet());
    }

    /** Drops every recorded ungenerated (predicted) terminal of this kind in {@code dimension}, dirtying the data if any went; returns whether any did. */
    static boolean dropPredicted(CargoSavedData data, ResourceKey<Level> dimension, CargoSavedData.TerminalKind kind) {
        boolean dropped = data.terminals.values().removeIf(t -> !t.generated() && t.kind() == kind && t.pos().dimension().equals(dimension));
        if (dropped) data.setDirty();
        return dropped;
    }

    /**
     * The outpost placement this level's generator actually uses, or null when it places none (a Superflat or custom generator without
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
     * The chunk each placement region would start an outpost in, for the regions reaching {@code max} blocks of {@code from}, kept when its middle is within {@code [min, max]} horizontally; nearest first.
     * {@link RandomSpreadStructurePlacement#getPotentialStructureChunk} takes the coordinates of any chunk in a region, as vanilla's locate passes them, not the region's index.
     * At most {@link #MAX_REGIONS} regions are walked, in a square around the region holding {@code from}, so a cap keeps the closest sites.
     */
    static List<ChunkPos> candidateChunks(long seed, RandomSpreadStructurePlacement placement, BlockPos from, int min, int max) {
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
