package dev.skydock.data;

import dev.skydock.Skydock;
import dev.skydock.block.Era;
import dev.skydock.block.FenceConnections;
import dev.skydock.block.LiftCellBlock;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.cargo.Shop;
import dev.skydock.engine.EngineBodyBlock;
import dev.skydock.engine.EngineControllerBlock;
import dev.skydock.engine.EngineDesign;
import dev.skydock.engine.EngineShape;
import dev.skydock.engine.Forming;
import dev.skydock.engine.FuelOils;
import dev.skydock.engine.NozzleBlock;
import dev.skydock.part.BrassConduitBlock;
import dev.skydock.part.SmokestackBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;

/**
 * The built-in shipyard catalog. Coordinates are dock-local: the deck begins at y=1,
 * the bow faces the controller at low z, and every hull starts three blocks behind it.
 *
 * <p>The catalog deliberately authors decorations as a second layer. Omitting that
 * layer changes the preview and bill of materials without changing structural mass,
 * lift demand, or the connected launchable core.</p>
 */
public final class ShipPatterns {
    private static final int FRONT_MARGIN = 3;
    private ShipPatterns() {}

    /** Built-ins merged with datapack patterns; swapped whole by {@link #setData} so readers never see a partial reload. */
    private static volatile Merged merged;

    private record Merged(List<ShipPattern> all, Map<ResourceLocation, ShipPattern> byId, Map<DockTier, List<ShipPattern>> byTier) {
        static Merged of(List<ShipPattern> patterns) { return new Merged(patterns, indexById(patterns), indexByTier(patterns)); }
    }

    private static Merged merged() {
        Merged current = merged;
        if (current == null) merged = current = Merged.of(Catalog.ALL);
        return current;
    }

    public static List<ShipPattern> all() { return merged().all(); }

    public static List<ShipPattern> forTier(DockTier tier) {
        return merged().byTier().getOrDefault(tier, List.of());
    }

    public static Optional<ShipPattern> get(ResourceLocation id) {
        return Optional.ofNullable(merged().byId().get(id));
    }

    /** The loaded steam twin of {@code original}: the first pattern whose {@code steamTwinOf} names it. */
    public static Optional<ShipPattern> steamTwin(ResourceLocation original) { return steamTwin(all(), original); }

    static Optional<ShipPattern> steamTwin(List<ShipPattern> patterns, ResourceLocation original) {
        for (ShipPattern pattern : patterns) if (original.equals(pattern.steamTwinOf())) return Optional.of(pattern);
        return Optional.empty();
    }

    /**
     * Replaces the datapack patterns. A data pattern whose id matches a built-in of the same tier takes the
     * built-in's place in the list; the rest follow the built-ins in id order.
     */
    public static void setData(Map<ResourceLocation, ShipPattern> patterns) {
        merged = Merged.of(merge(Catalog.ALL, patterns));
    }

    static List<ShipPattern> merge(List<ShipPattern> builtIns, Map<ResourceLocation, ShipPattern> data) {
        Map<ResourceLocation, ShipPattern> remaining = new java.util.TreeMap<>(data);
        List<ShipPattern> result = new ArrayList<>(builtIns.size() + data.size());
        for (ShipPattern builtIn : builtIns) {
            ShipPattern replacement = remaining.remove(builtIn.id());
            // Keeping the tier keeps every tier stocked, so a dock always has a default pattern.
            if (replacement != null && replacement.tier() != builtIn.tier()) {
                Skydock.LOGGER.error("Ship pattern {} replaces a {} built-in and must keep its tier; ignoring it", builtIn.id(), builtIn.tier().key());
                replacement = null;
            }
            result.add(replacement != null ? replacement : builtIn);
        }
        result.addAll(remaining.values());
        return List.copyOf(result);
    }

    /**
     * The pattern a fresh dock of {@code tier} opens on: the first that is free to everyone and shown in this pack (a turbine design only
     * with fuel oil, a steam twin only without), else the tier's first.
     */
    public static ShipPattern defaultFor(DockTier tier) {
        List<ShipPattern> patterns = forTier(tier);
        if (patterns.isEmpty()) throw new IllegalArgumentException("No pattern for " + tier);
        return defaultFor(patterns, Shop::hasTurbine, FuelOils.available());
    }

    static ShipPattern defaultFor(List<ShipPattern> patterns, java.util.function.Predicate<ShipPattern> turbine, boolean oilAvailable) {
        for (ShipPattern pattern : patterns)
            if (!pattern.shopOnly() && Shop.fuelVisible(turbine.test(pattern), Shop.isTwin(pattern), oilAvailable)) return pattern;
        return patterns.getFirst();
    }

    private static final class Catalog {
        private static final List<ShipPattern> ALL = createCatalog(Palette.production());
    }

    /** A railing's, brass conduit's, duct's or smokestack's connections to the cells {@code at} reads; any other state comes back unchanged. */
    static BlockState resolveConnected(BlockState state, BlockPos pos, java.util.function.Function<BlockPos, BlockState> at) {
        if (state.getBlock() instanceof FenceBlock) return FenceConnections.resolve(state, pos, at, EmptyBlockGetter.INSTANCE);
        return SmokestackBlock.resolve(dev.skydock.engine.DuctBlock.resolve(BrassConduitBlock.resolve(state, pos, at), pos, at), pos, at);
    }
    /** A loader-free catalog used by unit tests to exercise the exact production geometry. */
    static List<ShipPattern> createTestCatalog() { return createCatalog(Palette.vanillaTestPalette()); }

    private static List<ShipPattern> createCatalog(Palette palette) {
        List<ShipPattern> patterns = new ArrayList<>(15);
        patterns.add(cutter(palette, "scout_cutter", DockTier.SCOUT, new CutterPlan(11, 19, 9, 1, 5, 4, false, 0), false));
        patterns.add(twinHull(palette, "scout_twinhull", DockTier.SCOUT, new TwinPlan(11, 19, 9, 1, 5, 4, false, 0, 0, false), false));
        patterns.add(hauler(palette, "scout_hauler", DockTier.SCOUT, new HaulerPlan(11, 19, 9, 1, 3, 3, 4, false), false));

        patterns.add(cutter(palette, "brig_cutter", DockTier.BRIG, new CutterPlan(17, 27, 12, 2, 9, 5, false, 3), false));
        patterns.add(twinHull(palette, "brig_twinhull", DockTier.BRIG, new TwinPlan(17, 27, 12, 2, 5, 4, true, 2, 2, false), false));
        patterns.add(hauler(palette, "brig_hauler", DockTier.BRIG, new HaulerPlan(17, 27, 12, 2, 5, 4, 7, true), false));

        // Each turbine design is followed by its steam twin, which a pack without fuel oil shows in its place.
        CutterPlan cruiserCutter = new CutterPlan(23, 35, 15, 3, 13, 7, true, 5);
        TwinPlan cruiserTwin = new TwinPlan(23, 35, 15, 2, 7, 5, true, 3, 3, true);
        HaulerPlan cruiserHauler = new HaulerPlan(23, 35, 15, 2, 5, 5, 8, true);
        patterns.add(cutter(palette, "cruiser_cutter", DockTier.CRUISER, cruiserCutter, false));
        patterns.add(cutter(palette, "cruiser_cutter", DockTier.CRUISER, cruiserCutter, true));
        patterns.add(twinHull(palette, "cruiser_twinhull", DockTier.CRUISER, cruiserTwin, false));
        patterns.add(twinHull(palette, "cruiser_twinhull", DockTier.CRUISER, cruiserTwin, true));
        patterns.add(hauler(palette, "cruiser_hauler", DockTier.CRUISER, cruiserHauler, false));
        patterns.add(hauler(palette, "cruiser_hauler", DockTier.CRUISER, cruiserHauler, true));

        patterns.add(cutter(palette, "dreadnought_cutter", DockTier.DREADNOUGHT, new CutterPlan(29, 43, 18, 3, 17, 10, true, 6), false));
        patterns.add(twinHull(palette, "dreadnought_twinhull", DockTier.DREADNOUGHT, new TwinPlan(29, 43, 18, 3, 9, 7, true, 5, 3, true), false));
        patterns.add(hauler(palette, "dreadnought_hauler", DockTier.DREADNOUGHT, new HaulerPlan(29, 43, 18, 3, 7, 6, 10, true), false));
        return List.copyOf(patterns);
    }

    /** One engine of a built-in: its design and its controller's offset across the keel. */
    private record Mount(EngineDesign design, int dx) {}

    /**
     * A built-in's engines: its tier's (a small steam engine, a medium one, a large turbine, an aether drive), or on a Cruiser steam
     * twin two medium steam engines side by side where the turbine stood.
     */
    private static List<Mount> mounts(DockTier tier, boolean steamTwin) {
        if (steamTwin) {
            if (tier != DockTier.CRUISER) throw new IllegalArgumentException("Only Cruiser designs carry turbines, so only they have steam twins");
            EngineDesign medium = design("steam_engine_medium");
            return List.of(new Mount(medium, -4), new Mount(medium, 4));
        }
        return List.of(new Mount(design(switch (tier) {
            case SCOUT -> "steam_engine_small";
            case BRIG -> "steam_engine_medium";
            case CRUISER -> "turbine_engine_large";
            case DREADNOUGHT -> "aether_engine_large";
        }), 0));
    }

    private static EngineDesign design(String id) { return EngineDesign.byId(id).orElseThrow(); }

    /** A builder for pattern {@code id}, or for its steam twin {@code <id>_steam}, which names {@code id} as its original. */
    private static Builder builder(Palette palette, DockTier tier, String id, boolean steamTwin) {
        return new Builder(tier, palette, steamTwin ? Skydock.id(id) : null);
    }
    private static String idOf(String id, boolean steamTwin) { return steamTwin ? id + "_steam" : id; }

    /** Every engine's lowest outlet in the outlet row {@code z - 1}, nearest the keel {@code cx} first. */
    private static BlockPos riserOutlet(List<BlockPos> outlets, int z, int cx) {
        return outlets.stream().filter(o -> o.getZ() == z - 1)
                .min(Comparator.<BlockPos>comparingInt(o -> Math.abs(o.getX() - cx)).thenComparingInt(BlockPos::getY).thenComparingInt(BlockPos::getX))
                .orElseThrow(() -> new IllegalStateException("No engine outlet one row fore of the transom at z=" + z));
    }

    /**
     * The aft drive: a duct run along the transom row {@code z} at height {@code y}, spanning {@code from..to} and widened to every
     * jet and riser; from each engine a riser joins its outlets to the run; and on top of the run the aft jets, blowing astern.
     */
    private static void transom(Builder b, Era era, List<List<BlockPos>> engines, int cx, int z, int y, int from, int to, int[] jets) {
        int lo = from, hi = to;
        for (List<BlockPos> outlets : engines) {
            BlockPos outlet = riserOutlet(outlets, z, cx);
            for (int yy = Math.min(y, outlet.getY()); yy <= Math.max(y, outlet.getY()); yy++) {
                if (yy == y + 1) for (int jet : jets) if (jet == outlet.getX()) throw new IllegalStateException("A jet stands on the riser at x=" + jet);
                if (yy != y) b.duct(era, outlet.getX(), yy, z);
            }
            lo = Math.min(lo, outlet.getX()); hi = Math.max(hi, outlet.getX());
        }
        for (int jet : jets) { lo = Math.min(lo, jet); hi = Math.max(hi, jet); }
        for (int x = lo; x <= hi; x++) b.duct(era, x, y, z);
        for (int jet : jets) b.nozzle(era, jet, y + 1, z, Direction.SOUTH);
    }

    /** Aft jet positions across a keel at {@code cx}: one just off it, two either side, three with one on it; four for two engines. */
    private static int[] aftJets(int count, int cx) {
        return switch (count) {
            case 1 -> new int[] {cx - 1};
            case 2 -> new int[] {cx - 2, cx + 2};
            case 3 -> new int[] {cx - 2, cx, cx + 2};
            case 4 -> new int[] {cx - 6, cx - 2, cx + 2, cx + 6};
            default -> throw new IllegalArgumentException(count + " aft jets");
        };
    }

    /** Aft jets per tier: enough to pass every engine's thrust (steam 2, exhaust 3, aether 4 a jet). */
    private static int aftJetCount(DockTier tier, boolean steamTwin) {
        return steamTwin ? 4 : switch (tier) {
            case SCOUT -> 1;
            case BRIG -> 2;
            case CRUISER, DREADNOUGHT -> 3;
        };
    }

    /** The span of x the engines cover: {min, max}. */
    private static int[] engineSpan(Builder b) {
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        for (BlockPos[] box : b.engineBoxes) { min = Math.min(min, box[0].getX()); max = Math.max(max, box[1].getX()); }
        return new int[] {min, max};
    }

    private static Map<ResourceLocation, ShipPattern> indexById(List<ShipPattern> patterns) {
        Map<ResourceLocation, ShipPattern> result = new LinkedHashMap<>();
        for (ShipPattern pattern : patterns) {
            if (result.put(pattern.id(), pattern) != null) throw new IllegalStateException("Duplicate ship pattern id " + pattern.id());
        }
        return Collections.unmodifiableMap(result);
    }

    private static Map<DockTier, List<ShipPattern>> indexByTier(List<ShipPattern> patterns) {
        Map<DockTier, List<ShipPattern>> result = new EnumMap<>(DockTier.class);
        for (DockTier tier : DockTier.values())
            result.put(tier, patterns.stream().filter(pattern -> pattern.tier() == tier).toList());
        return Collections.unmodifiableMap(result);
    }

    /** Hull and envelope proportions for one cutter; every other dimension is derived from them. */
    private record CutterPlan(int width, int length, int height, int deckY, int envelopeWidth, int envelopeHeight,
                              boolean holdAndForecastle, int cabinHalf) {}

    private static ShipPattern cutter(Palette palette, String id, DockTier tier, CutterPlan plan, boolean steamTwin) {
        Builder b = builder(palette, tier, id, steamTwin);
        int width = plan.width(), length = plan.length(), height = plan.height(), deckY = plan.deckY(), ch = plan.cabinHalf();
        boolean big = plan.holdAndForecastle();
        int x0 = centeredX(tier, width), z0 = FRONT_MARGIN, cx = x0 + width / 2, full = width / 2;
        int top = deckY + 1;                              // waist bulwark course; floor of the raised decks
        int bowRun = Math.max(5, length / 3), sternRun = Math.max(3, length / 8);
        int transom = length - 2;                         // last hull row; the final row carries only the rudder
        int qStart = transom - Math.max(6, length / 4 + 2) + 1, cabinFront = qStart + 3;
        int fcEnd = big ? bowRun - 2 : 0;                 // forecastle rows 1..fcEnd
        int stairX = 3;
        int[] halves = new int[transom + 1];
        for (int z = 0; z <= transom; z++) halves[z] = cutterHalf(z, full, bowRun, sternRun, transom);
        BlockState plank = Blocks.SPRUCE_PLANKS.defaultBlockState(), dark = Blocks.DARK_OAK_PLANKS.defaultBlockState();
        BlockState log = Blocks.SPRUCE_LOG.defaultBlockState();

        // The engine stands on the quarterdeck, its outlets one row fore of the transom and its controls facing the bow; a chest, a
        // furnace and the fuel stores stand beside it. Everything after it builds around it.
        List<Mount> mounts = mounts(tier, steamTwin);
        Era era = mounts.getFirst().design().era();
        int zc = z0 + transom - mounts.getFirst().design().length();
        List<List<BlockPos>> outlets = new ArrayList<>();
        for (Mount mount : mounts) outlets.add(b.engine(mount.design(), cx + mount.dx(), top + 1, zc, Direction.NORTH));
        int[] span = engineSpan(b);
        b.block(span[0] - 1, top + 1, z0 + transom - 2, Blocks.CHEST.defaultBlockState());
        b.block(span[1] + 1, top + 1, z0 + transom - 2, Blocks.FURNACE.defaultBlockState());
        b.store(era, span[0] - 1, top + 1, z0 + transom - 3, Direction.NORTH);
        if (steamTwin) b.store(era, span[1] + 1, top + 1, z0 + transom - 3, Direction.NORTH);

        // Hull. The deck edge is a log wale; below it each layer narrows by one and ends in an inward-facing
        // upside-down stair. Large hulls are hollow under the waist, leaving a two-high cargo hold.
        BlockState wale = log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);
        BlockState keel = Blocks.DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);
        BlockState hatch = Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF, Half.TOP);
        int hatchZ = fcEnd + 2;
        for (int z = 0; z <= transom; z++) {
            int h = halves[z], zz = z0 + z;
            for (int x = cx - h; x <= cx + h; x++) {
                int dx = Math.abs(x - cx);
                b.block(x, deckY, zz, h > 0 && dx == h ? wale : big && (z == hatchZ || z == hatchZ + 1) && dx <= 1 ? hatch : plank);
            }
            for (int k = 1; k <= deckY; k++) {
                int y = deckY - k, hk = h - k;
                boolean hold = big && y > 0 && y < deckY && z > fcEnd && z < qStart && hk >= 2;
                if (!hold) {
                    b.block(cx, y, zz, y > 0 ? dark : z == length / 2 ? palette.ballast() : keel);
                    for (int x = cx - hk + 1; x < cx + hk; x++) if (x != cx) b.block(x, y, zz, dark);
                }
                if (hk >= 1) { b.block(cx - hk, y, zz, bilge(Direction.EAST)); b.block(cx + hk, y, zz, bilge(Direction.WEST)); }
            }
        }
        if (big) {
            // A ladder on a post under the hatch, barrels along the hold walls, lanterns on some of them.
            for (int y = 1; y < deckY; y++) {
                b.block(cx, y, z0 + hatchZ + 2, log);
                b.block(cx, y, z0 + hatchZ + 1, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
            }
            for (int z = hatchZ + 4; z < qStart - 1; z += 3)
                for (int sx = -1; sx <= 1; sx += 2) b.block(cx + sx * (halves[z] - 3), 1, z0 + z, Blocks.BARREL.defaultBlockState());
            for (int z = hatchZ + 4; z < qStart - 1; z += 6)
                for (int sx = -1; sx <= 1; sx += 2) b.decorIfEmpty(cx + sx * (halves[z] - 3), 2, z0 + z, palette.lantern());
        }

        // Bulwarks: a solid course around the waist with boarding ports amidships, and around the raised decks.
        int port = (Math.max(bowRun, fcEnd + 3) + qStart) / 2;
        List<int[]> waist = course(halves, fcEnd + 1, qStart - 1).stream()
                .filter(cell -> !(cell[1] == port && Math.abs(cell[0]) == full)).toList();
        for (int[] cell : waist) b.block(cx + cell[0], top, z0 + cell[1], dark);
        List<int[]> fore = big ? course(halves, 1, fcEnd) : List.of();
        b.block(cx, top, z0, log);                                                   // stem post
        if (big) b.block(cx, top + 1, z0, log);
        List<int[]> stern = course(halves, qStart, transom);
        for (int[] cell : fore) b.coreIfEmpty(cx + cell[0], top, z0 + cell[1], dark);
        for (int[] cell : stern) b.coreIfEmpty(cx + cell[0], top, z0 + cell[1], dark);
        for (int z = 1; z <= transom; z++) if ((big && z <= fcEnd) || z >= qStart)
            for (int x = cx - halves[z]; x <= cx + halves[z]; x++) b.coreIfEmpty(x, top, z0 + z, plank);
        int th = halves[transom];
        List<int[]> sternRail = new ArrayList<>(stern);
        for (int dx = -th + 1; dx < th; dx++) sternRail.add(new int[] {dx, transom});
        for (int[] cell : fore) b.coreIfEmpty(cx + cell[0], top + 1, z0 + cell[1], dark);
        for (int[] cell : sternRail) b.coreIfEmpty(cx + cell[0], top + 1, z0 + cell[1], dark);
        for (int sx = -1; sx <= 1; sx += 2) b.stair(cx + sx * stairX, top, z0 + qStart - 1, Direction.SOUTH);
        if (big) for (int sx = -1; sx <= 1; sx += 2) b.stair(cx + sx * stairX, top, z0 + fcEnd + 1, Direction.NORTH);
        b.fill(cx, 0, z0 + length - 1, cx, top + 1, z0 + length - 1, log);        // rudder post

        // Helm on the quarterdeck with its wheel toward the pilot, clear of the engine's controls, crew seats, and a mooring clamp at the bow.
        int helmZ = Math.min(z0 + qStart + 1, zc - 2);
        b.block(cx, top + 1, helmZ, palette.aftHelm());
        for (int sx = -1; sx <= 1; sx += 2) b.block(cx + sx * 2, top + 1, helmZ, palette.seat());
        b.block(cx, top + (big ? 1 : 0), z0 + 2, palette.clamp());
        if (!big && ch > 0)                               // mid-size hulls stow barrels on deck; large ones in the hold
            for (int z = qStart - 4; z <= qStart - 3; z++)
                for (int sx = -1; sx <= 1; sx += 2) b.block(cx + sx * (full - 1), top, z0 + z, Blocks.BARREL.defaultBlockState());

        // Envelope: a hollow airship envelope with a blunt nose and a tapered tail; its top row is the height limit.
        int ew = plan.envelopeWidth(), eh = plan.envelopeHeight();
        int ze0 = z0 + Math.max(2, bowRun / 3), ze1 = z0 + (ch == 0 ? qStart - 1 : cabinFront - 2);
        Set<BlockPos> envelope = envelope(cx, ze0, ze1, ew, eh, height - 1);
        for (BlockPos cell : skin(envelope)) b.block(cell.getX(), cell.getY(), cell.getZ(), palette.lift());

        fins(b, envelope, cx, height - eh + eh / 2, Math.max(1, ew / 5));

        // Frames: posts up to the envelope, with a crossbeam only where it clears the pilot's eye line.
        int postX = Math.max(1, ew / 2 - 1), envelopeLength = ze1 - ze0;
        double eye = top + 1 + 1.62;
        for (int fz : new int[] {Math.max(ze0 + envelopeLength / 4, z0 + fcEnd + 3), Math.min(ze1 - envelopeLength / 4, z0 + qStart - 3)})
            frame(b, envelope, cx - postX, cx + postX, fz, top, eye + .3);

        // Decorations: railings along every bulwark course and deck lip, flags, and lanterns.
        for (int[] cell : waist) b.decorIfEmpty(cx + cell[0], top + 1, z0 + cell[1], palette.railing());
        for (int[] cell : fore) b.decorIfEmpty(cx + cell[0], top + 2, z0 + cell[1], palette.railing());
        for (int[] cell : sternRail) b.decorIfEmpty(cx + cell[0], top + 2, z0 + cell[1], palette.railing());
        for (int lip : big ? new int[] {qStart, fcEnd} : new int[] {qStart})
            for (int x = cx - halves[lip] + 1; x < cx + halves[lip]; x++)
                // No railing between the helm and its seats where the helm stands on the quarterdeck's lip.
                if (Math.abs(x - cx) != stairX && !(helmZ == z0 + lip && Math.abs(x - cx) <= 2)) b.decorIfEmpty(x, top + 1, z0 + lip, palette.railing());
        b.decorIfEmpty(cx, top + (big ? 2 : 1), z0, palette.flag());
        b.decorIfEmpty(cx, top + 2, z0 + length - 1, palette.lantern());

        // The drive: a duct run along the transom rail joins the outlets to the aft jets on top of it and to a side jet at each corner.
        transom(b, era, outlets, cx, z0 + transom, top + 1, cx - th + 1, cx + th - 1, aftJets(aftJetCount(tier, steamTwin), cx));
        b.nozzle(era, cx - th, top + 1, z0 + transom, Direction.WEST);
        b.nozzle(era, cx + th, top + 1, z0 + transom, Direction.EAST);
        String key = "pattern.skydock." + idOf(id, steamTwin);
        return b.pattern(idOf(id, steamTwin), key + ".name", key + ".description");
    }

    /** Hull half-width at row z: a sine-curved bow, a straight waist, and a gently drawn-in stern. */
    private static int cutterHalf(int z, int full, int bowRun, int sternRun, int transom) {
        if (z == 0) return 0;
        if (z < bowRun) return Math.max(1, (int) Math.round(full * Math.sin(Math.PI / 2 * z / bowRun)));
        if (z > transom - sternRun) {
            double t = (z - (transom - sternRun)) / (double) sternRun;
            return full - (int) Math.round(full * .35 * t * t);
        }
        return full;
    }

    /** Bulwark cells as {dx, z}. Where the hull narrows or widens the course steps along the wider row, so no diagonal gap opens. */
    private static List<int[]> course(int[] halves, int from, int to) {
        TreeSet<int[]> cells = new TreeSet<>(Comparator.<int[]>comparingInt(cell -> cell[1]).thenComparingInt(cell -> cell[0]));
        for (int z = from; z <= to; z++) {
            int h = halves[z], low = h;
            if (z > from) {
                int previous = halves[z - 1];
                if (h > previous) low = previous;
                else for (int o = h; o < previous; o++) { cells.add(new int[] {o, z - 1}); cells.add(new int[] {-o, z - 1}); }
            }
            for (int o = low; o <= h; o++) { cells.add(new int[] {o, z}); cells.add(new int[] {-o, z}); }
        }
        return List.copyOf(cells);
    }

    /** The one-cell outer skin of a solid, bridged where it would otherwise meet itself only along an edge. */
    private static List<BlockPos> skin(Set<BlockPos> solid) {
        Comparator<BlockPos> order = Comparator.<BlockPos>comparingInt(p -> p.getX()).thenComparingInt(p -> p.getY()).thenComparingInt(p -> p.getZ());
        Set<BlockPos> skin = new HashSet<>();
        for (BlockPos cell : solid) for (Direction direction : Direction.values())
            if (!solid.contains(cell.relative(direction))) { skin.add(cell); break; }
        List<BlockPos> ordered = new ArrayList<>(skin);
        ordered.sort(order);
        for (BlockPos cell : ordered)
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) for (int k = -1; k <= 1; k++) {
                if (Math.abs(i) + Math.abs(j) + Math.abs(k) != 2 || !skin.contains(cell.offset(i, j, k))) continue;
                List<BlockPos> via = new ArrayList<>(2);
                if (i != 0) via.add(cell.offset(i, 0, 0));
                if (j != 0) via.add(cell.offset(0, j, 0));
                if (k != 0) via.add(cell.offset(0, 0, k));
                if (via.stream().anyMatch(skin::contains)) continue;
                for (BlockPos bridge : via) if (solid.contains(bridge)) { skin.add(bridge); break; }
            }
        List<BlockPos> result = new ArrayList<>(skin);
        result.sort(order);
        return result;
    }

    private static int lowest(Set<BlockPos> cells, int x, int z) {
        return cells.stream().filter(cell -> cell.getX() == x && cell.getZ() == z).mapToInt(BlockPos::getY).min().orElseThrow();
    }

    private static BlockState bilge(Direction inward) {
        return Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, inward)
                .setValue(StairBlock.HALF, Half.TOP).setValue(StairBlock.SHAPE, StairsShape.STRAIGHT);
    }

    /** Proportions for one twin-hull: two slender hulls joined by a bridge deck; everything else is derived. */
    private record TwinPlan(int width, int length, int height, int deckY, int envelopeWidth, int envelopeHeight,
                            boolean twinEnvelopes, int cabinHalf, int cabinWalls, boolean bowSpan) {}

    private static ShipPattern twinHull(Palette palette, String id, DockTier tier, TwinPlan plan, boolean steamTwin) {
        Builder b = builder(palette, tier, id, steamTwin);
        int width = plan.width(), length = plan.length(), height = plan.height(), deckY = plan.deckY(), ch = plan.cabinHalf();
        int x0 = centeredX(tier, width), z0 = FRONT_MARGIN, cx = x0 + width / 2;
        int hullHalf = ((width / 4) | 1) / 2, top = deckY + 1;
        int[] hulls = {x0 + hullHalf, x0 + width - 1 - hullHalf};
        int innerLeft = hulls[0] + hullHalf + 1, innerRight = hulls[1] - hullHalf - 1;
        int bowRun = Math.max(4, length / 4), sternRun = Math.max(2, length / 10), transom = length - 2;
        int bStart = length * 2 / 5, bEnd = length * 3 / 4;
        int[] halves = new int[transom + 1];
        for (int z = 0; z <= transom; z++) halves[z] = cutterHalf(z, hullHalf, bowRun, sternRun, transom);
        BlockState plank = Blocks.SPRUCE_PLANKS.defaultBlockState(), dark = Blocks.DARK_OAK_PLANKS.defaultBlockState();
        BlockState log = Blocks.SPRUCE_LOG.defaultBlockState(), wale = log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);
        BlockState keel = Blocks.DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);

        // The engine stands across the channel on the after end of the bridge deck, its outlets one row fore of the transoms.
        List<Mount> mounts = mounts(tier, steamTwin);
        Era era = mounts.getFirst().design().era();
        int zc = z0 + transom - mounts.getFirst().design().length();
        List<List<BlockPos>> outlets = new ArrayList<>();
        for (Mount mount : mounts) outlets.add(b.engine(mount.design(), cx + mount.dx(), top, zc, Direction.NORTH));
        int engineLeft = engineSpan(b)[0];
        if (engineLeft - 1 >= innerLeft) b.store(era, engineLeft - 1, top, zc, Direction.NORTH);
        else for (int sx : steamTwin ? new int[] {-1, 1} : new int[] {-1}) b.store(era, cx + sx * 2, top, zc - 1, Direction.NORTH);

        // Two hulls shaped like small cutters: a sine bow, a log wale, and a keel under a narrowing bilge.
        for (int hull : hulls) for (int z = 0; z <= transom; z++) {
            int h = halves[z], zz = z0 + z;
            for (int x = hull - h; x <= hull + h; x++) b.block(x, deckY, zz, h > 0 && Math.abs(x - hull) == h ? wale : plank);
            for (int k = 1; k <= deckY; k++) {
                int y = deckY - k, hk = h - k;
                b.block(hull, y, zz, y > 0 ? dark : z == length / 2 ? palette.ballast() : keel);
                for (int x = hull - hk + 1; x < hull + hk; x++) if (x != hull) b.block(x, y, zz, dark);
                if (hk >= 1) { b.block(hull - hk, y, zz, bilge(Direction.EAST)); b.block(hull + hk, y, zz, bilge(Direction.WEST)); }
            }
        }

        // The bridge deck, running aft under the engine, plus a gangway span forward on the larger ships, join the hulls; beams run under their edges.
        List<int[]> decks = new ArrayList<>();
        decks.add(new int[] {bStart, transom - 1});
        if (plan.bowSpan()) decks.add(new int[] {bowRun + 1, bowRun + 3});
        BlockState beam = log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        for (int[] deck : decks) for (int z = deck[0]; z <= deck[1]; z++) {
            for (int x = innerLeft; x <= innerRight; x++) b.block(x, deckY, z0 + z, plank);
            if (z == deck[0] || z == deck[1]) for (int x = innerLeft; x <= innerRight; x++) b.block(x, deckY - 1, z0 + z, beam);
        }

        // Bulwarks around each hull, open on the inner edge wherever a deck joins it; the decks are walled fore and aft.
        List<int[]> rail = new ArrayList<>();
        int port = (bStart + bEnd) / 2;
        for (int hull : hulls) {
            int inward = hull == hulls[0] ? 1 : -1;
            for (int[] cell : course(halves, 1, transom)) {
                boolean inner = Integer.signum(cell[0]) == inward;
                if (inner && decks.stream().anyMatch(deck -> cell[1] > deck[0] && cell[1] < deck[1])) continue;
                if (!inner && cell[1] == port && Math.abs(cell[0]) == hullHalf) continue;          // boarding port
                rail.add(new int[] {hull + cell[0], cell[1]});
            }
            for (int dx = -halves[transom] + 1; dx < halves[transom]; dx++) rail.add(new int[] {hull + dx, transom});
            b.block(hull, top, z0, log);                                                            // stem post
            b.fill(hull, 0, z0 + length - 1, hull, top, z0 + length - 1, log);                      // rudder
        }
        for (int[] deck : decks) for (int x = innerLeft; x <= innerRight; x++) { rail.add(new int[] {x, deck[0]}); rail.add(new int[] {x, deck[1]}); }
        b.block(cx, top, z0 + bStart, palette.clamp());
        for (int[] cell : rail) b.coreIfEmpty(cell[0], top, z0 + cell[1], dark);

        // The helm stands on the bridge, looking down the open channel between the hulls.
        b.block(cx, top, z0 + bStart + 2, palette.aftHelm());
        for (int sx = -1; sx <= 1; sx += 2) b.block(cx + sx * 2, top, z0 + bStart + 2, palette.seat());
        int roof = -1, cabinFront = bStart + 4, back = bEnd - 1;
        if (ch == 0) {
            b.block(cx - 2, top, z0 + bEnd - 1, Blocks.CHEST.defaultBlockState());
            b.block(cx + 2, top, z0 + bEnd - 1, Blocks.FURNACE.defaultBlockState());
        } else roof = cabin(b, cx, ch, top, plan.cabinWalls(), z0 + cabinFront, z0 + back, plan.cabinWalls() >= 3);

        // Envelopes: one over the bridge on the smallest ship, otherwise a long envelope over each hull.
        int ew = plan.envelopeWidth(), eh = plan.envelopeHeight();
        if (!plan.twinEnvelopes()) {
            Set<BlockPos> envelope = envelope(cx, z0 + bStart - 1, z0 + bEnd, ew, eh, height - 1);
            for (BlockPos cell : skin(envelope)) b.block(cell.getX(), cell.getY(), cell.getZ(), palette.lift());
            fins(b, envelope, cx, height - eh + eh / 2, Math.max(1, ew / 5));
            for (int fz : new int[] {z0 + bStart, Math.min(z0 + bEnd, zc - 2)}) frame(b, envelope, cx - ew / 2, cx + ew / 2, fz, top, top + 2);
        } else for (int hull : hulls) {
            // Flush with the hull's outer side so the envelope overhangs the channel, never the ship's beam.
            int ex = hull == hulls[0] ? x0 + ew / 2 : x0 + width - 1 - ew / 2;
            // Centered on the bridge and a little over half the ship's length, like a pair of pontoons.
            int reach = length * 11 / 40, middle = (bStart + bEnd) / 2;
            int ze0 = z0 + middle - reach, ze1 = z0 + Math.min(transom - 2, middle + reach), span = ze1 - ze0;
            Set<BlockPos> envelope = envelope(ex, ze0, ze1, ew, eh, height - 1);
            for (BlockPos cell : skin(envelope)) b.block(cell.getX(), cell.getY(), cell.getZ(), palette.lift());
            fins(b, envelope, ex, height - eh + eh / 2, Math.max(1, ew / 5));
            List<Integer> frames = new ArrayList<>(List.of(ze0 + span / 4, ze1 - span / 4));
            if (span > 24) frames.add(ze0 + span / 2);
            for (int fz : frames) frame(b, envelope, hull - hullHalf, hull + hullHalf, fz, top, top + 2);
        }

        // Decorations: railings along every bulwark, flags on the stems, lanterns on the rudders.
        for (int hull : hulls) {
            b.decorIfEmpty(hull, top + 1, z0, palette.flag());
            b.decorIfEmpty(hull, top + 1, z0 + length - 1, palette.lantern());
        }
        for (int[] cell : rail) if (!(cell[0] == cx && cell[1] == bStart)) b.decorIfEmpty(cell[0], top + 1, z0 + cell[1], palette.railing());
        if (roof > 0 && plan.cabinWalls() >= 3) roofDeck(b, palette, cx, ch, roof, z0 + cabinFront, z0 + back);

        // The drive: a duct run along the transoms joins the outlets to the aft jets on top of it, at least one over each hull.
        int count = tier == DockTier.SCOUT ? 2 : aftJetCount(tier, steamTwin), left = hulls[0], right = hulls[1];
        int[] jets = switch (count) {
            case 2 -> new int[] {left + 1, right - 1};
            case 3 -> new int[] {left + 1, cx, right - 1};
            default -> new int[] {left - 1, left + 1, right - 1, right + 1};
        };
        transom(b, era, outlets, cx, z0 + transom, top, left + 1, right - 1, jets);
        String key = "pattern.skydock." + idOf(id, steamTwin);
        return b.pattern(idOf(id, steamTwin), key + ".name", key + ".description");
    }

    /** Proportions for one hauler: a broad barge, a long deckhouse, and four envelope pods on pylons. */
    private record HaulerPlan(int width, int length, int height, int deckY, int podWidth, int podHeight, int podLength, boolean upperDeck) {}

    private static ShipPattern hauler(Palette palette, String id, DockTier tier, HaulerPlan plan, boolean steamTwin) {
        Builder b = builder(palette, tier, id, steamTwin);
        int width = plan.width(), length = plan.length(), height = plan.height(), deckY = plan.deckY();
        boolean upper = plan.upperDeck();
        int x0 = centeredX(tier, width), z0 = FRONT_MARGIN, cx = x0 + width / 2, full = width / 2, top = deckY + 1;
        int bowRun = Math.max(3, width / 3), transom = length - 2;
        int[] halves = new int[transom + 1];
        for (int z = 0; z <= transom; z++) {
            double t = (bowRun - z - .5) / bowRun;
            halves[z] = z < bowRun ? Math.max(2, (int) Math.round(full * Math.sqrt(1 - t * t)))
                    : z >= transom - 1 ? full - (z - transom + 2) : full;
        }
        BlockState plank = Blocks.SPRUCE_PLANKS.defaultBlockState(), dark = Blocks.DARK_OAK_PLANKS.defaultBlockState();
        BlockState log = Blocks.SPRUCE_LOG.defaultBlockState(), pane = Blocks.GLASS_PANE.defaultBlockState();
        BlockState wale = log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);
        BlockState keel = Blocks.DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);

        // The engine stands on the stern deck behind the deckhouse, its outlets one row fore of the transom, its controls looking into
        // the deckhouse's after door.
        List<Mount> mounts = mounts(tier, steamTwin);
        Era era = mounts.getFirst().design().era();
        int he = transom - 1 - mounts.getFirst().design().length(), hs = bowRun + 2, dh = full - 2;
        List<List<BlockPos>> outlets = new ArrayList<>();
        Set<Integer> doors = new HashSet<>(Set.of(cx));
        for (Mount mount : mounts) {
            outlets.add(b.engine(mount.design(), cx + mount.dx(), top, z0 + he + 1, Direction.NORTH));
            doors.add(cx + mount.dx());
        }

        // A barge hull: a round bow, straight sides down to a chamfered bottom, and a squared stern.
        for (int z = 0; z <= transom; z++) {
            int h = halves[z], zz = z0 + z;
            for (int x = cx - h; x <= cx + h; x++) b.block(x, deckY, zz, Math.abs(x - cx) == h ? wale : plank);
            for (int y = deckY - 1; y >= 0; y--) {
                int hk = y == 0 ? h - 1 : h;
                b.block(cx, y, zz, y > 0 ? dark : z == length / 2 ? palette.ballast() : keel);
                for (int x = cx - hk + 1; x < cx + hk; x++) if (x != cx) b.block(x, y, zz, dark);
                if (y > 0) { b.block(cx - hk, y, zz, dark); b.block(cx + hk, y, zz, dark); }
                else { b.block(cx - hk, y, zz, bilge(Direction.EAST)); b.block(cx + hk, y, zz, bilge(Direction.WEST)); }
            }
        }

        // Bulwark all round, with boarding ports on the bow deck and the engine set into the stern.
        List<int[]> rail = new ArrayList<>();
        int port = hs - 2;
        for (int[] cell : course(halves, 0, transom)) if (!(cell[1] == port && Math.abs(cell[0]) == full)) rail.add(cell);
        for (int dx = -halves[0] + 1; dx < halves[0]; dx++) rail.add(new int[] {dx, 0});
        for (int dx = -halves[transom] + 1; dx < halves[transom]; dx++) rail.add(new int[] {dx, transom});
        b.fill(cx, 0, z0 + length - 1, cx, top, z0 + length - 1, log);                                  // rudder
        b.block(cx + 2, top, z0 + 2, palette.clamp());
        for (int[] cell : rail) b.coreIfEmpty(cx + cell[0], top, z0 + cell[1], dark);

        // The deckhouse: a glazed hold lined with barrels and an aft cabin under a walkable upper deck, or on the
        // smallest hauler an open-sided workshop bay under a plain roof.
        int partition = upper ? he - Math.max(4, length / 7) : -1;
        for (int z = hs; z <= he; z++) for (int y = top; y <= top + 1; y++) {
            boolean post = z == hs || z == he || z == partition || (z - hs) % 3 == 0;
            for (int sx = -1; sx <= 1; sx += 2) if (upper || post) b.block(cx + sx * dh, y, z0 + z, post ? log : y == top ? plank : pane);
            if (upper && (z == hs || z == he || z == partition))                                          // doorways on the centerline,
                for (int x = cx - dh + 1; x < cx + dh; x++) if (x != cx && !(z == he && doors.contains(x))) b.block(x, y, z0 + z, plank); // and aft to each engine
        }
        int roofEnd = he;
        for (int z = hs; z <= roofEnd; z++) for (int x = cx - dh; x <= cx + dh; x++) b.block(x, top + 2, z0 + z, dark);
        if (upper) {
            for (int z = hs + 1; z < partition; z++) for (int sx = -1; sx <= 1; sx += 2)
                b.block(cx + sx * (dh - 1), top, z0 + z, Blocks.BARREL.defaultBlockState());
            for (int z = hs + 2; z < partition; z += 4) for (int sx = -1; sx <= 1; sx += 2) b.decorIfEmpty(cx + sx * (dh - 1), top + 1, z0 + z, palette.lantern());
            b.block(cx - dh + 1, top, z0 + he - 1, Blocks.CHEST.defaultBlockState());
            b.block(cx + dh - 1, top, z0 + he - 1, Blocks.FURNACE.defaultBlockState());
            b.block(cx + dh - 1, top, z0 + partition + 1, Blocks.CRAFTING_TABLE.defaultBlockState());
            b.store(era, cx - dh + 1, top, z0 + partition + 1, Direction.EAST);
            if (steamTwin) b.store(era, cx - dh + 1, top, z0 + partition + 2, Direction.EAST);
            // Stairs up to the upper deck beside the forward door; the helm stands at its aft end.
            b.stair(cx - 2, top, z0 + hs - 3, Direction.SOUTH);
            b.block(cx - 2, top, z0 + hs - 2, log); b.stair(cx - 2, top + 1, z0 + hs - 2, Direction.SOUTH);
            b.fill(cx - 2, top, z0 + hs - 1, cx - 2, top + 1, z0 + hs - 1, log); b.stair(cx - 2, top + 2, z0 + hs - 1, Direction.SOUTH);
            b.block(cx, top + 3, z0 + he - 1, palette.aftHelm());
            for (int sx = -1; sx <= 1; sx += 2) b.block(cx + sx * 2, top + 3, z0 + he - 1, palette.seat());
        } else {
            b.block(cx - 2, top, z0 + he - 1, Blocks.CHEST.defaultBlockState());
            b.block(cx + 2, top, z0 + he - 1, Blocks.FURNACE.defaultBlockState());
            b.block(cx - 2, top, z0 + hs + 1, Blocks.CRAFTING_TABLE.defaultBlockState());
            b.block(cx + 2, top, z0 + hs + 1, Blocks.BARREL.defaultBlockState());
            b.block(cx, top, z0 + he - 1, palette.aftHelm());
            b.block(cx - 2, top, z0 + he - 2, palette.seat());
            b.store(era, cx + 2, top, z0 + he - 2, Direction.WEST);
        }

        // Four envelope pods riding low over the side decks, each on a pair of struts from the bulwark, and a signal
        // mast with a yard that carries the ship to its full height.
        int pw = plan.podWidth(), podHalf = pw / 2, pl = Math.min(plan.podLength(), (he - hs) / 2);
        int podBottom = upper ? top + 5 : top + 3, podTop = Math.min(height - 1, podBottom + plan.podHeight() - 1);
        for (int[] rows : new int[][] {{hs, hs + pl - 1}, {he - pl + 1, he}}) for (int sx = -1; sx <= 1; sx += 2) {
            int px = cx + sx * (full - podHalf), mid = z0 + (rows[0] + rows[1]) / 2, strut = cx + sx * full;
            Set<BlockPos> pod = envelope(px, z0 + rows[0], z0 + rows[1], pw, podTop - podBottom + 1, podTop);
            for (BlockPos cell : skin(pod)) b.block(cell.getX(), cell.getY(), cell.getZ(), palette.lift());
            for (int row : new int[] {rows[0] + pl / 3, rows[1] - pl / 3}) {
                int z = z0 + row;
                while (!hasColumn(pod, strut, z) && z != mid) z += Integer.signum(mid - z);
                b.fill(strut, top + 1, z, strut, lowest(pod, strut, z) - 1, z, log);
            }
        }
        int mastZ = z0 + (upper ? hs + 1 : (hs + he) / 2), yard = upper ? 2 : 1;
        b.fill(cx, top + 3, mastZ, cx, height - 1, mastZ, log);
        b.fill(cx - yard, height - 2, mastZ, cx - 1, height - 2, mastZ, log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        b.fill(cx + 1, height - 2, mastZ, cx + yard, height - 2, mastZ, log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        b.decorIfEmpty(cx, height, mastZ, palette.flag());

        // Decorations: railings on the bulwark and the upper deck's edge, a bow flag, lanterns.
        b.decorIfEmpty(cx, top + 1, z0, palette.flag());
        b.decorIfEmpty(cx, top + 1, z0 + length - 1, palette.lantern());
        for (int[] cell : rail) b.decorIfEmpty(cx + cell[0], top + 1, z0 + cell[1], palette.railing());
        if (upper) {
            for (int z = hs; z <= roofEnd; z++) for (int sx = -1; sx <= 1; sx += 2) b.decorIfEmpty(cx + sx * dh, top + 3, z0 + z, palette.railing());
            for (int x = cx - dh + 1; x < cx + dh; x++) {
                if (x != cx - 2) b.decorIfEmpty(x, top + 3, z0 + hs, palette.railing());                 // stair landing stays open
                b.decorIfEmpty(x, top + 3, z0 + roofEnd, palette.railing());
            }
        }

        // The drive: a duct run along the transom joins the outlets to the aft jets on top of it, and a run down the stern and along the
        // keel feeds the lift jets in the bottom, two or four of them, blowing down.
        transom(b, era, outlets, cx, z0 + transom, top, cx, cx, aftJets(aftJetCount(tier, steamTwin), cx));
        int[] lift = tier == DockTier.SCOUT ? new int[] {z0 + transom - 2} : new int[] {z0 + transom - 1, z0 + transom - 3};
        liftJets(b, era, cx, z0 + transom, top, deckY >= 2 ? 1 : 0, lift, tier.ordinal() >= DockTier.CRUISER.ordinal() ? 3 : 2);
        String key = "pattern.skydock." + idOf(id, steamTwin);
        return b.pattern(idOf(id, steamTwin), key + ".name", key + ".description");
    }

    /**
     * Lift jets fed from the transom run at {@code (cx, y, z)}: a riser down the stern to {@code feedY}, a run forward along the keel,
     * and a cross run at each of {@code rows} ending {@code reach} either side in a jet in the bottom (y 0), blowing down.
     */
    private static void liftJets(Builder b, Era era, int cx, int z, int y, int feedY, int[] rows, int reach) {
        for (int yy = feedY; yy < y; yy++) b.duct(era, cx, yy, z);
        int front = java.util.Arrays.stream(rows).min().orElseThrow();
        for (int zz = front; zz < z; zz++) b.duct(era, cx, feedY, zz);
        for (int row : rows) {
            for (int x = cx - reach; x <= cx + reach; x++) if (feedY > 0 || Math.abs(x - cx) < reach) b.duct(era, x, feedY, row);
            for (int sx = -1; sx <= 1; sx += 2) b.nozzle(era, cx + sx * reach, 0, row, Direction.DOWN);
        }
    }

    /** A cabin with log walls, windows, a centerline doorway, and a flat roof one block wider, optionally reached by a ladder; returns the roof's y. */
    private static int cabin(Builder b, int cx, int ch, int floor, int walls, int front, int back, boolean ladder) {
        BlockState plank = Blocks.SPRUCE_PLANKS.defaultBlockState(), log = Blocks.SPRUCE_LOG.defaultBlockState(), pane = Blocks.GLASS_PANE.defaultBlockState();
        for (int y = floor; y < floor + walls; y++) {
            for (int z = front; z <= back; z++)
                for (int sx = -1; sx <= 1; sx += 2) b.block(cx + sx * ch, y, z, y == floor + 1 && z > front && z < back ? pane : log);
            for (int x = cx - ch + 1; x < cx + ch; x++) {
                if (x != cx || y > floor + 1) b.block(x, y, front, plank);
                b.block(x, y, back, y == floor + 1 && Math.abs(x - cx) <= 1 ? pane : plank);
            }
        }
        b.block(cx - ch + 1, floor, back - 1, Blocks.CHEST.defaultBlockState());
        b.block(cx + ch - 1, floor, back - 1, Blocks.FURNACE.defaultBlockState());
        int roof = floor + walls;
        if (ladder) for (int y = floor; y <= roof; y++)
            b.block(cx + ch - 1, y, front - 1, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
        for (int z = front - 1; z <= back; z++) for (int x = cx - ch - 1; x <= cx + ch + 1; x++) b.coreIfEmpty(x, roof, z, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        return roof;
    }

    /** Railings and a flag that turn a flat cabin roof into a lookout deck; the ladder lands at the front right. */
    private static void roofDeck(Builder b, Palette palette, int cx, int ch, int roof, int front, int back) {
        for (int z = front - 1; z <= back; z++) for (int sx = -1; sx <= 1; sx += 2) b.decorIfEmpty(cx + sx * (ch + 1), roof + 1, z, palette.railing());
        for (int x = cx - ch; x <= cx + ch; x++) {
            b.decorIfEmpty(x, roof + 1, back, palette.railing());
            if (x != cx + ch - 1) b.decorIfEmpty(x, roof + 1, front - 1, palette.railing());
        }
        b.decorIfEmpty(cx, roof + 1, back - 1, palette.flag());
    }

    /** A solid airship envelope along z with a blunt nose, a tapered tail and an elliptical section; its top row is {@code topY}. */
    private static Set<BlockPos> envelope(int cx, int ze0, int ze1, int ew, int eh, int topY) {
        double a = ew / 2.0, c = eh / 2.0, yc = topY + 1 - c, zc = (ze0 + ze1 + 1) / 2.0, halfLength = (ze1 - ze0 + 1) / 2.0;
        Set<BlockPos> envelope = new HashSet<>();
        for (int z = ze0; z <= ze1; z++) {
            double t = (z + .5 - zc) / halfLength;
            double r = Math.sqrt(Math.max(0, 1 - (t < 0 ? Math.pow(Math.abs(t), 3.5) : t * t)));
            if (r <= 0) continue;
            for (int y = topY + 1 - eh; y <= topY; y++) for (int x = cx - ew / 2; x <= cx + ew / 2; x++) {
                double dx = (x - cx) / (a * r), dy = (y + .5 - yc) / (c * r);
                if (dx * dx + dy * dy <= 1) envelope.add(new BlockPos(x, y, z));
            }
        }
        return envelope;
    }

    /** Flat trapdoor fins either side of an envelope's last three rows. */
    private static void fins(Builder b, Set<BlockPos> envelope, int cx, int finY, int span) {
        List<Integer> rows = envelope.stream().map(BlockPos::getZ).distinct().sorted().toList();
        for (int z : rows.subList(Math.max(0, rows.size() - 3), rows.size())) {
            OptionalInt edge = envelope.stream().filter(p -> p.getZ() == z && p.getY() == finY).mapToInt(BlockPos::getX).max();
            if (edge.isEmpty()) continue;
            int reach = edge.getAsInt() - cx;
            for (int o = reach + 1; o < reach + 1 + span; o++)
                for (int sx = -1; sx <= 1; sx += 2) b.block(cx + sx * o, finY, z, Blocks.SPRUCE_TRAPDOOR.defaultBlockState());
        }
    }

    /**
     * Two posts carrying an envelope at row {@code fz}, joined by a crossbeam under it when the beam clears
     * {@code minBeamY}. A post standing on a bulwark starts above it.
     */
    private static void frame(Builder b, Set<BlockPos> envelope, int left, int right, int fz, int baseY, double minBeamY) {
        BlockState log = Blocks.SPRUCE_LOG.defaultBlockState();
        int beamY = Integer.MAX_VALUE;
        for (int x = left; x <= right; x++) if (hasColumn(envelope, x, fz)) beamY = Math.min(beamY, lowest(envelope, x, fz) - 1);
        if (beamY == Integer.MAX_VALUE) throw new IllegalStateException("No envelope above the frame at z=" + fz);
        boolean beamed = beamY >= minBeamY || !hasColumn(envelope, left, fz) || !hasColumn(envelope, right, fz);
        for (int x : new int[] {left, right}) {
            int from = b.occupied(x, baseY, fz) ? baseY + 1 : baseY;
            b.fill(x, from, fz, x, beamed ? beamY - 1 : lowest(envelope, x, fz) - 1, fz, log);
        }
        if (!beamed) return;
        b.fill(left, beamY, fz, right, beamY, fz, log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        if (beamY - 1 >= baseY + 2)                                 // hang lanterns only above the railings
            for (int x : new int[] {left + 1, right - 1})
                b.decorIfEmpty(x, beamY - 1, fz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    private static boolean hasColumn(Set<BlockPos> cells, int x, int z) {
        return cells.stream().anyMatch(cell -> cell.getX() == x && cell.getZ() == z);
    }

    private static int centeredX(DockTier tier, int width) { return (tier.width - width) / 2; }
    /** The blocks a palette builds engines, ducts, jets and fuel stores from: the game's own, or vanilla stand-ins for tests. */
    private interface Machinery {
        /** The formed body state of {@code design}'s cell {@code cell} for a controller facing {@code facing}. */
        BlockState body(EngineDesign design, int cell, Direction facing);
        /** The formed, unlit controller of {@code design} facing {@code facing}. */
        BlockState controller(EngineDesign design, Direction facing);
        BlockState duct(Era era);
        BlockState jet(Era era, Direction blows);
        /** The era's fuel store: a Fuel Bunker for steam, an Oil Tank for turbines, a Crystal Rack for aether. */
        BlockState store(Era era, Direction facing);
    }

    private record Palette(BlockState helm, BlockState seat, BlockState ballast, BlockState lift, Machinery machinery,
                           BlockState lantern, BlockState awning, BlockState railing, BlockState flag, BlockState clamp) {
        /** The helm model's wheel faces north; turn it toward a pilot standing aft and looking at the bow. */
        private BlockState aftHelm() { return helm.trySetValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH); }
        private static Palette production() {
            return new Palette(SkydockBlocks.HELM.get().defaultBlockState(), SkydockBlocks.SEAT.get().defaultBlockState(),
                    SkydockBlocks.BALLAST.get().defaultBlockState(), SkydockBlocks.LIFT_CELL.get().defaultBlockState(), PRODUCTION,
                    SkydockBlocks.BRASS_LANTERN.get().defaultBlockState(), SkydockBlocks.CANVAS_AWNING.get().defaultBlockState(),
                    SkydockBlocks.TIMBER_RAILING.get().defaultBlockState(), SkydockBlocks.SIGNAL_FLAG.get().defaultBlockState(),
                    SkydockBlocks.CLAMP.get().defaultBlockState());
        }
        private static Palette vanillaTestPalette() {
            return new Palette(Blocks.LECTERN.defaultBlockState(), Blocks.OAK_STAIRS.defaultBlockState(), Blocks.IRON_BLOCK.defaultBlockState(),
                    Blocks.WHITE_WOOL.defaultBlockState(), STAND_INS, Blocks.LANTERN.defaultBlockState(),
                    Blocks.CYAN_WOOL.defaultBlockState(), Blocks.OAK_FENCE.defaultBlockState(), Blocks.CYAN_BANNER.defaultBlockState(),
                    Blocks.LODESTONE.defaultBlockState());
        }
    }

    private static final Machinery PRODUCTION = new Machinery() {
        public BlockState body(EngineDesign design, int cell, Direction facing) {
            return BuiltInRegistries.BLOCK.get(Skydock.id(design.id())).defaultBlockState()
                    .setValue(EngineBodyBlock.cellProperty(design), cell).setValue(EngineBodyBlock.FACING, facing);
        }
        public BlockState controller(EngineDesign design, Direction facing) {
            Block controls = switch (design.era()) {
                case STEAM -> SkydockBlocks.STEAM_ENGINE_CONTROLS.get();
                case TURBINE -> SkydockBlocks.TURBINE_ENGINE_CONTROLS.get();
                case AETHER -> SkydockBlocks.AETHER_ENGINE_BREECH.get();
            };
            return controls.defaultBlockState().setValue(EngineControllerBlock.FORMED, design.formed())
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, facing).setValue(EngineControllerBlock.LIT, false);
        }
        public BlockState duct(Era era) {
            return (switch (era) {
                case STEAM -> SkydockBlocks.STEAM_PIPE;
                case TURBINE -> SkydockBlocks.EXHAUST_TRUNK;
                case AETHER -> SkydockBlocks.AETHER_CONDUIT;
            }).get().defaultBlockState();
        }
        public BlockState jet(Era era, Direction blows) {
            return (switch (era) {
                case STEAM -> SkydockBlocks.STEAM_JET;
                case TURBINE -> SkydockBlocks.EXHAUST_JET;
                case AETHER -> SkydockBlocks.AETHER_JET;
            }).get().defaultBlockState().setValue(NozzleBlock.FACING, blows);
        }
        public BlockState store(Era era, Direction facing) {
            Block store = switch (era) {
                case STEAM -> SkydockBlocks.FUEL_BUNKER.get();
                case TURBINE -> SkydockBlocks.OIL_TANK.get();
                case AETHER -> SkydockBlocks.CRYSTAL_RACK.get();
            };
            return store.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        }
    };

    /**
     * Vanilla stand-ins that no hull furnishing uses: a controller block per design (loom, stonecutter, beehive, carved pumpkin,
     * jack o'lantern), per-era body blocks by role, and per-era duct, jet and store blocks.
     */
    private static final Machinery STAND_INS = new Machinery() {
        public BlockState body(EngineDesign design, int cell, Direction facing) {
            EngineShape.Role role = EngineShape.of(design).cells().get(cell).role();
            Block[] roles = switch (design.era()) {
                case STEAM -> new Block[] {Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS};
                case TURBINE -> new Block[] {Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_TILES, Blocks.CHISELED_DEEPSLATE};
                case AETHER -> new Block[] {Blocks.QUARTZ_BRICKS, Blocks.SMOOTH_QUARTZ, Blocks.CHISELED_QUARTZ_BLOCK};
            };
            return roles[role.ordinal()].defaultBlockState();
        }
        public BlockState controller(EngineDesign design, Direction facing) {
            Block controls = switch (design.id()) {
                case "steam_engine_small" -> Blocks.LOOM;
                case "steam_engine_medium" -> Blocks.STONECUTTER;
                case "turbine_engine_medium" -> Blocks.BEEHIVE;
                case "turbine_engine_large" -> Blocks.CARVED_PUMPKIN;
                default -> Blocks.JACK_O_LANTERN;
            };
            return controls.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        }
        public BlockState duct(Era era) {
            return (switch (era) { case STEAM -> Blocks.CHAIN; case TURBINE -> Blocks.IRON_BARS; case AETHER -> Blocks.LIGHTNING_ROD; }).defaultBlockState();
        }
        public BlockState jet(Era era, Direction blows) {
            return (switch (era) { case STEAM -> Blocks.DISPENSER; case TURBINE -> Blocks.DROPPER; case AETHER -> Blocks.OBSERVER; })
                    .defaultBlockState().setValue(BlockStateProperties.FACING, blows);
        }
        public BlockState store(Era era, Direction facing) {
            return (switch (era) { case STEAM -> Blocks.SMITHING_TABLE; case TURBINE -> Blocks.CAULDRON; case AETHER -> Blocks.CHISELED_BOOKSHELF; })
                    .defaultBlockState().trySetValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        }
    };

    private static final class Builder {
        private final DockTier tier;
        private final Palette palette;
        private final LinkedHashMap<BlockPos, ShipPattern.Block> cells = new LinkedHashMap<>();
        /** Every cell of every engine placed, and each engine's box (min corner, max corner), which hull lighting keeps out of. */
        private final Set<BlockPos> engineCells = new HashSet<>();
        private final List<BlockPos[]> engineBoxes = new ArrayList<>();
        private final Map<BlockPos, Direction> jets = new LinkedHashMap<>();
        private final ResourceLocation steamTwinOf;

        private Builder(DockTier tier, Palette palette, ResourceLocation steamTwinOf) { this.tier = tier; this.palette = palette; this.steamTwinOf = steamTwinOf; }

        /**
         * Places a formed engine whole, controller {@code (x, y, z)} facing {@code facing}, and returns its outlet cells. It goes in
         * first: any later placement on one of its cells throws, unless it only fills empty cells.
         */
        private List<BlockPos> engine(EngineDesign design, int x, int y, int z, Direction facing) {
            BlockPos controller = new BlockPos(x, y, z);
            Map<BlockPos, BlockState> body = Forming.formStates(controller, facing, design, i -> palette.machinery().body(design, i, facing));
            Map<BlockPos, BlockState> all = new LinkedHashMap<>();
            all.put(controller, palette.machinery().controller(design, facing));
            all.putAll(body);
            BlockPos min = controller, max = controller;
            for (Map.Entry<BlockPos, BlockState> cell : all.entrySet()) {
                BlockPos pos = cell.getKey();
                put(pos.getX(), pos.getY(), pos.getZ(), cell.getValue(), false, false);
                engineCells.add(pos);
                min = new BlockPos(Math.min(min.getX(), pos.getX()), Math.min(min.getY(), pos.getY()), Math.min(min.getZ(), pos.getZ()));
                max = new BlockPos(Math.max(max.getX(), pos.getX()), Math.max(max.getY(), pos.getY()), Math.max(max.getZ(), pos.getZ()));
            }
            engineBoxes.add(new BlockPos[] {min, max});
            EngineShape shape = EngineShape.of(design);
            List<BlockPos> outlets = new ArrayList<>();
            for (EngineShape.Cell cell : shape.cells()) if (cell.role() == EngineShape.Role.OUTLET) outlets.add(shape.world(controller, facing, cell));
            return outlets;
        }
        /** A duct of {@code era}, set into whatever hull block stands there (never into an engine). */
        private void duct(Era era, int x, int y, int z) { fit(new BlockPos(x, y, z), palette.machinery().duct(era)); }
        /** A jet of {@code era} blowing {@code blows}, set into whatever hull block stands there; what it blows into must stay clear. */
        private void nozzle(Era era, int x, int y, int z, Direction blows) {
            BlockPos pos = new BlockPos(x, y, z);
            fit(pos, palette.machinery().jet(era, blows));
            jets.put(pos, blows);
        }
        private void store(Era era, int x, int y, int z, Direction facing) { block(x, y, z, palette.machinery().store(era, facing)); }
        /** Sets a duct or jet into a cell, replacing only hull timber or a decoration: never an engine, a fitting or a fuel store. */
        private void fit(BlockPos pos, BlockState state) {
            if (engineCells.contains(pos)) throw new IllegalStateException("A duct or jet at " + pos + " would cut into an engine");
            ShipPattern.Block previous = cells.get(pos);
            if (previous != null && !previous.decoration() && previous.state().getBlock() != state.getBlock() && !hull(previous.state()))
                throw new IllegalStateException("A duct or jet at " + pos + " would replace " + previous.state().getBlock());
            cells.put(pos, new ShipPattern.Block(pos, state, false));
        }
        /** Plain hull timber, which a duct or jet may be set into: the built-ins' planks, logs, stairs and slabs (read without tags, which tests never bind). */
        private static boolean hull(BlockState state) {
            Block block = state.getBlock();
            return block == Blocks.SPRUCE_PLANKS || block == Blocks.DARK_OAK_PLANKS || block instanceof RotatedPillarBlock
                    || block instanceof StairBlock || block instanceof net.minecraft.world.level.block.SlabBlock;
        }
        private boolean inEngineBox(BlockPos pos) {
            for (BlockPos[] box : engineBoxes)
                if (pos.getX() >= box[0].getX() && pos.getX() <= box[1].getX() && pos.getY() >= box[0].getY() && pos.getY() <= box[1].getY()
                        && pos.getZ() >= box[0].getZ() && pos.getZ() <= box[1].getZ()) return true;
            return false;
        }
        /** A decoration in front of a jet comes off, so the jet blows clear whether decorations are built or not; a hull block there is a mistake. */
        private void clearJetMouths() {
            for (Map.Entry<BlockPos, Direction> jet : jets.entrySet()) {
                BlockPos mouth = jet.getKey().relative(jet.getValue());
                ShipPattern.Block there = cells.get(mouth);
                if (there == null) continue;
                if (!there.decoration()) throw new IllegalStateException("The jet at " + jet.getKey() + " blows into " + there.state().getBlock() + " at " + mouth);
                cells.remove(mouth);
            }
        }

        private void block(int x, int y, int z, BlockState state) { put(x, y, z, state, false, false); }
        private void decorIfEmpty(int x, int y, int z, BlockState state) { put(x, y, z, state, true, true); }
        private void coreIfEmpty(int x, int y, int z, BlockState state) { put(x, y, z, state, false, true); }
        private boolean occupied(int x, int y, int z) { return cells.containsKey(new BlockPos(x, y, z)); }
        private void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState state) {
            for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) for (int x = x1; x <= x2; x++) block(x, y, z, state);
        }
        private void decorFill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState state) {
            for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) for (int x = x1; x <= x2; x++) decorIfEmpty(x, y, z, state);
        }
        private void put(int x, int y, int z, BlockState state, boolean decoration, boolean onlyIfEmpty) {
            BlockPos pos = new BlockPos(x, y, z);
            ShipPattern.Block previous = cells.get(pos);
            if (!onlyIfEmpty && previous != null && engineCells.contains(pos))
                throw new IllegalStateException("A " + state.getBlock() + " at " + pos + " would cut into an engine");
            if (previous == null) cells.put(pos, new ShipPattern.Block(pos, state, decoration));
            else if (!onlyIfEmpty && (previous.state().getBlock() != state.getBlock() || previous.decoration() != decoration))
                throw new IllegalStateException("Conflicting authored blocks at " + pos + ": " + previous.state().getBlock() + " and " + state.getBlock());
        }
        private void stair(int x, int y, int z, Direction facing) {
            block(x, y, z, Blocks.SPRUCE_STAIRS.defaultBlockState()
                    .setValue(StairBlock.FACING, facing).setValue(StairBlock.SHAPE, StairsShape.STRAIGHT));
        }
        private void support(int x, int minY, int maxY, int z) {
            fill(x, minY, z, x, maxY, z, Blocks.SPRUCE_LOG.defaultBlockState());
        }
        private void balloonArray(int x, int y, int z, int rowsX, int rowsZ) {
            fill(x, y, z, x + rowsX * 2 - 1, y + rowsX * 2 - 1, z + rowsZ * 2 - 1, palette.lift());
        }
        private ShipPattern pattern(String id, String name, String description) {
            lightDarkFloors();
            clearJetMouths();
            resolveNeighborStates();
            return new ShipPattern(Skydock.id(id), name, description, tier, List.copyOf(cells.values()), false, steamTwinOf);
        }
        /** Structural lanterns light every covered floor, so the decoration toggle never leaves a dark hold for mobs. */
        private void lightDarkFloors() {
            Map<BlockPos, BlockState> structure = new java.util.HashMap<>();
            for (ShipPattern.Block cell : cells.values()) if (!cell.decoration()) structure.put(cell.pos(), cell.state());
            HullLighting.light(structure, palette.lantern(), (pos, state) -> {
                structure.put(pos, state);
                cells.put(pos, new ShipPattern.Block(pos, state, false));      // over a decoration, if one stood there
            }, pos -> !inEngineBox(pos));
        }
        private void resolveNeighborStates() {
            for (Map.Entry<BlockPos, ShipPattern.Block> entry : cells.entrySet()) {
                ShipPattern.Block cell = entry.getValue();
                BlockState state = cell.state();
                if (state.getBlock() == palette.lift().getBlock() && state.hasProperty(LiftCellBlock.NORTH)) {
                    state = state.setValue(LiftCellBlock.NORTH, isLift(entry.getKey().north()));
                    state = state.setValue(LiftCellBlock.EAST, isLift(entry.getKey().east()));
                    state = state.setValue(LiftCellBlock.SOUTH, isLift(entry.getKey().south()));
                    state = state.setValue(LiftCellBlock.WEST, isLift(entry.getKey().west()));
                    state = state.setValue(LiftCellBlock.UP, isLift(entry.getKey().above()));
                    state = state.setValue(LiftCellBlock.DOWN, isLift(entry.getKey().below()));
                } else if (state.getBlock() instanceof IronBarsBlock) {
                    IronBarsBlock pane = (IronBarsBlock) state.getBlock();
                    state = state.setValue(CrossCollisionBlock.NORTH, paneConnects(pane, entry.getKey().north(), Direction.SOUTH));
                    state = state.setValue(CrossCollisionBlock.EAST, paneConnects(pane, entry.getKey().east(), Direction.WEST));
                    state = state.setValue(CrossCollisionBlock.SOUTH, paneConnects(pane, entry.getKey().south(), Direction.NORTH));
                    state = state.setValue(CrossCollisionBlock.WEST, paneConnects(pane, entry.getKey().west(), Direction.EAST));
                } else {
                    state = resolveConnected(state, entry.getKey(), this::stateAt);
                }
                entry.setValue(new ShipPattern.Block(entry.getKey(), state, cell.decoration()));
            }
        }
        private boolean isLift(BlockPos pos) {
            ShipPattern.Block cell = cells.get(pos);
            return cell != null && cell.state().getBlock() == palette.lift().getBlock();
        }
        private BlockState stateAt(BlockPos pos) {
            ShipPattern.Block cell = cells.get(pos);
            return cell == null ? Blocks.AIR.defaultBlockState() : cell.state();
        }
        private boolean paneConnects(IronBarsBlock pane, BlockPos neighborPos, Direction faceTowardPane) {
            ShipPattern.Block neighbor = cells.get(neighborPos);
            return neighbor != null && pane.attachsTo(neighbor.state(),
                    neighbor.state().isFaceSturdy(EmptyBlockGetter.INSTANCE, neighborPos, faceTowardPane));
        }
    }
}
