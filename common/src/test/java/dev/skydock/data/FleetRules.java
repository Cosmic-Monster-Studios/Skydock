package dev.skydock.data;

import com.google.gson.JsonObject;
import dev.skydock.part.RampGeometry;
import dev.skydock.ship.HullStats;
import dev.skydock.ship.NozzleJob;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.TreeMap;
import java.util.stream.Stream;

import static dev.skydock.data.DockTier.BRIG;
import static dev.skydock.data.DockTier.CRUISER;
import static dev.skydock.data.DockTier.DREADNOUGHT;
import static dev.skydock.data.DockTier.SCOUT;
import static dev.skydock.data.ShipPattern.Unlock.NONE;
import static dev.skydock.data.ShipPattern.Unlock.NPC;
import static dev.skydock.data.ShipPattern.Unlock.PRIZE;
import static dev.skydock.data.ShipPattern.Unlock.SHOP;

/**
 * What every ship in the catalog keeps beyond {@link PatternAudit}: it is driven as {@link #ROSTER} says, a player can gather what it is
 * made of, it builds without a block changing on its own, no floor aboard is dark, every garden bed gets the light it needs, every cannon
 * can be worked, and the crew ({@link CrewWalk}) can come aboard from the ground and walk from the helm to everything there is to use.
 * Skydock blocks are judged by vanilla stand-ins, since no Skydock block is registered in a test.
 */
final class FleetRules {
    private FleetRules() {}

    /** Mirrors ShipRenderer.MAX_PART_DRAWS: past it, the parts of a frame stop animating. */
    static final int PART_BUDGET = 200;
    /** How far a hand reaches, how near a gunner comes to a cannon, and how high the eyes are. */
    private static final double REACH = 4.5, GUNNER = 2.6, EYE = 1.62;
    private static final Set<String> NEVER = Set.of("minecraft:water", "minecraft:lava", "minecraft:fire", "minecraft:soul_fire", "minecraft:campfire",
            "minecraft:soul_campfire", "minecraft:farmland", "minecraft:cauldron", "minecraft:water_cauldron", "minecraft:lava_cauldron", "minecraft:powder_snow_cauldron",
            "minecraft:daylight_detector", "minecraft:sculk_sensor", "minecraft:calibrated_sculk_sensor", "minecraft:observer");
    /** Skydock blocks that fill their cell with sturdy faces. */
    static final Set<String> CUBES = Set.of("riveted_plating", "lift_cell", "brass_porthole", "canopy_glass", "aether_envelope", "armour_plate");
    /** A lamp hung out ahead of the bow for looks, where no hand is meant to reach it. */
    private static final Map<String, BlockPos> LURES = Map.of("pirate_leviathan", new BlockPos(47, 23, 5));
    /** The blocks a garden grows in. */
    private static final Set<String> SOIL = Set.of("minecraft:dirt", "minecraft:soul_sand", "minecraft:coarse_dirt", "minecraft:rooted_dirt");

    /** Copper that has to age first, for hours of play a block. */
    private static final List<String> AGED = List.of("exposed_", "weathered_", "oxidized_");
    /** What a player in Survival cannot gather, or hardly ever: it breaks for good, only commands place it, it takes a charged creeper, or a frog fed with a cube of magma. */
    private static final List<String> NOBODYS = List.of("spawner", "vault", "barrier", "bedrock", "command_block", "structure_", "jigsaw", "end_portal_frame",
            "reinforced_deepslate", "budding_amethyst", "infested_", "suspicious_", "petrified_", "_head", "_skull", "froglight");
    /** What only an ocean monument gives. */
    private static final List<String> FAR = List.of("prismarine", "sea_lantern", "sponge");
    /** What takes a journey to the Nether or the End, or something from there to make it. */
    private static final List<String> BEYOND = List.of("quartz", "nether", "crimson", "warped", "blackstone", "basalt", "soul_", "shroomlight", "glowstone", "redstone_lamp",
            "brewing_stand", "copper_bulb", "comparator", "end_", "ender_", "purpur", "respawn_anchor", "lodestone");

    // ---- What each ship is ----

    /**
     * What drives a ship and how it is come by: its engines by design, then the fuel stores and cannons it carries at least, the jets that
     * blow aft, to the sides and down, the blocks a second it makes ahead and climbing at least, and the cargo pods it lifts besides itself.
     */
    record Drive(DockTier tier, ShipPattern.Unlock unlock, List<String> engines, int stores, int cannons, int aft, int side, int lift, double speed, double climb, int pods) {}

    private static final String SMALL = "steam_engine_small", MEDIUM = "steam_engine_medium", TURBINE = "turbine_engine_medium", GREAT = "turbine_engine_large", AETHER = "aether_engine_large";

    /** Every ship the mod ships, by id. */
    static final Map<String, Drive> ROSTER = new LinkedHashMap<>();
    static {
        free("scout_cutter", SCOUT, 1, 2, 0, 9.6, 2.4, 0, SMALL);
        free("scout_twinhull", SCOUT, 2, 0, 0, 9.6, 2.4, 0, SMALL);
        free("scout_hauler", SCOUT, 1, 0, 2, 9.6, 2.8, 2, SMALL);
        free("gull_courier", SCOUT, 1, 2, 0, 9.6, 0.55, 1, SMALL);
        free("lantern_moth", SCOUT, 1, 0, 2, 9.6, 1.6, 0, SMALL);
        ship("dragonfly", SCOUT, PRIZE, 1, 0, 2, 2, 0, 11.0, 0.55, 0, TURBINE);
        ship("dragonfly_steam", SCOUT, PRIZE, 1, 0, 2, 2, 0, 10.0, 0.55, 0, MEDIUM);
        free("brig_cutter", BRIG, 2, 2, 0, 10.0, 2.4, 0, MEDIUM);
        free("brig_twinhull", BRIG, 2, 0, 0, 10.0, 2.4, 0, MEDIUM);
        free("brig_hauler", BRIG, 2, 0, 4, 10.0, 3, 4, MEDIUM);
        ship("brig_freighter", BRIG, SHOP, 1, 0, 2, 0, 4, 10.0, 3, 8, MEDIUM);
        free("prospector", BRIG, 2, 0, 4, 10.0, 2.4, 4, MEDIUM);
        free("zephyr_yacht", BRIG, 2, 2, 0, 11.0, 0.6, 0, TURBINE);
        free("zephyr_yacht_steam", BRIG, 2, 2, 0, 10.0, 0.6, 0, MEDIUM);
        ship("corsair", BRIG, PRIZE, 1, 2, 2, 2, 0, 10.0, 0.6, 0, MEDIUM);
        free("cruiser_cutter", CRUISER, 3, 2, 0, 11.6, 2.4, 0, GREAT);
        ship("cruiser_cutter_steam", CRUISER, NONE, 2, 0, 4, 2, 0, 10.0, 2.4, 0, MEDIUM, MEDIUM);
        free("cruiser_twinhull", CRUISER, 3, 0, 0, 11.6, 2.4, 0, GREAT);
        ship("cruiser_twinhull_steam", CRUISER, NONE, 2, 0, 4, 0, 0, 10.0, 2.4, 0, MEDIUM, MEDIUM);
        free("cruiser_hauler", CRUISER, 3, 0, 4, 11.6, 3, 6, GREAT);
        ship("cruiser_hauler_steam", CRUISER, NONE, 2, 0, 4, 0, 4, 10.0, 3, 6, MEDIUM, MEDIUM);
        ship("cruiser_freighter", CRUISER, SHOP, 1, 0, 3, 0, 4, 11.6, 3, 8, GREAT);
        ship("cruiser_freighter_steam", CRUISER, SHOP, 2, 0, 4, 0, 4, 10.0, 3, 8, MEDIUM, MEDIUM);
        free("lifeline_tender", CRUISER, 3, 2, 4, 11.6, 2.4, 0, GREAT);
        free("lifeline_tender_steam", CRUISER, 4, 2, 4, 10.0, 2.4, 0, MEDIUM, MEDIUM);
        ship("horizon_surveyor", CRUISER, NONE, 2, 0, 3, 2, 0, 11.6, 0.6, 0, GREAT);
        ship("horizon_surveyor_steam", CRUISER, NONE, 3, 0, 4, 2, 0, 10.0, 0.6, 0, MEDIUM, MEDIUM);
        ship("ironclad_monitor", CRUISER, SHOP, 1, 4, 4, 2, 0, 11.6, 0.6, 0, GREAT, TURBINE);
        ship("ironclad_monitor_steam", CRUISER, SHOP, 2, 4, 6, 2, 0, 10.0, 0.6, 0, MEDIUM, MEDIUM, MEDIUM);
        free("dreadnought_cutter", DREADNOUGHT, 3, 2, 0, 12.5, 2.4, 0, AETHER);
        free("dreadnought_twinhull", DREADNOUGHT, 3, 0, 0, 12.5, 2.4, 0, AETHER);
        free("dreadnought_hauler", DREADNOUGHT, 3, 0, 4, 12.5, 3, 8, AETHER);
        ship("dreadnought_freighter", DREADNOUGHT, SHOP, 1, 0, 3, 0, 4, 12.5, 3, 8, AETHER);
        ship("bastion", DREADNOUGHT, SHOP, 2, 12, 6, 4, 0, 10.8, 0.6, 0, AETHER, GREAT);
        ship("bastion_steam", DREADNOUGHT, SHOP, 3, 12, 7, 4, 0, 10.8, 0.6, 0, AETHER, MEDIUM, MEDIUM);
        free("nomad_ark", DREADNOUGHT, 3, 4, 4, 11.7, 2.6, 0, AETHER);
        free("celestial_liner", DREADNOUGHT, 3, 2, 0, 11.9, 0.8, 0, AETHER);
        ship("pirate_magpie", SCOUT, NPC, 1, 2, 1, 2, 0, 9.6, 0.6, 0, SMALL);
        ship("pirate_black_kestrel", BRIG, NPC, 1, 4, 2, 2, 0, 10.0, 0.6, 0, MEDIUM);
        ship("pirate_grim_albatross", CRUISER, NPC, 1, 6, 3, 2, 0, 11.6, 0.6, 0, GREAT);
        ship("pirate_grim_albatross_steam", CRUISER, NPC, 2, 6, 4, 2, 0, 10.0, 0.6, 0, MEDIUM, MEDIUM);
        ship("pirate_leviathan", DREADNOUGHT, NPC, 1, 10, 3, 4, 0, 12.5, 0.55, 0, AETHER);
    }
    private static void free(String id, DockTier tier, int aft, int side, int lift, double speed, double climb, int pods, String... engines) { ship(id, tier, NONE, 1, 0, aft, side, lift, speed, climb, pods, engines); }
    private static void ship(String id, DockTier tier, ShipPattern.Unlock unlock, int stores, int cannons, int aft, int side, int lift, double speed, double climb, int pods, String... engines) {
        ROSTER.put(id, new Drive(tier, unlock, Stream.of(engines).sorted().toList(), stores, cannons, aft, side, lift, speed, climb, pods));
    }

    /** What one loaded cargo pod weighs, in kg. */
    private static final int POD = 40;

    /** A ship looked over by every rule: the findings, each starting with its rule's tag, and what the look counted. */
    static Fleet look(String id, JsonObject json) { return new Fleet(id, json); }

    static final class Fleet {
        final String id;
        final PatternAudit.Audit audit;
        final Map<BlockPos, String> cells;
        final Set<BlockPos> decorations = new HashSet<>();
        final List<PatternAudit.Engine> engines;
        final List<String> problems = new ArrayList<>();
        final List<BlockPos> plots = new ArrayList<>();
        int partDraws, entityDraws;

        Fleet(String id, JsonObject json) {
            this.id = id;
            audit = PatternAudit.audit(id, json);
            cells = PatternAudit.cells(id, json);
            engines = PatternAudit.engines(id, json);
            flagged(json, decorations);
            problems.addAll(audit.problems());
            floats();
            drives(json);
            gathered();
            hatches();
            lands();
            beds();
            settled();
            storm();
            smoke();
            draws();
            lit();
            gardens();
            sides();
            guns();
            walk();
        }

        void problem(String tag, String text) { problems.add(tag + ": " + text); }

        /** The cells a player may leave out: those of the characters the file lists as decorations. */
        private static void flagged(JsonObject json, Set<BlockPos> out) {
            if (!json.has("decorations")) return;
            Set<Character> trim = new HashSet<>();
            json.getAsJsonArray("decorations").forEach(c -> trim.add(c.getAsString().charAt(0)));
            for (int y = 0; y < json.getAsJsonArray("layers").size(); y++) {
                var rows = json.getAsJsonArray("layers").get(y).getAsJsonArray();
                for (int z = 0; z < rows.size(); z++) {
                    String row = rows.get(z).getAsString();
                    for (int x = 0; x < row.length(); x++) if (trim.contains(row.charAt(x))) out.add(new BlockPos(x, y, z));
                }
            }
        }

        void floats() {
            if (audit.helms() != 1) problem("count", audit.helms() + " helms, not one");
            if (audit.engines() < 1) problem("count", "no engine");
            if (audit.clamps() < 1) problem("count", "no mooring clamp");
            if (audit.lift() < audit.mass()) problem("lift", "lift " + (int) audit.lift() + " kg is under the mass of " + (int) audit.mass() + " kg");
            if (audit.liftSources() * 128L < audit.structural()) problem("lift", audit.liftSources() + " lift sources carry " + audit.liftSources() * 128 + " structural blocks, not " + audit.structural());
            for (PatternAudit.Engine e : engines) if (e.facing() != Direction.NORTH) problem("engine", e.design().id() + " at " + e.controller() + " faces " + e.facing() + ", not the bow");
        }

        /** The ship is what {@link #ROSTER} says of it. */
        void drives(JsonObject json) {
            Drive d = ROSTER.get(id);
            if (d == null) { problem("drive", id + " is not in the roster"); return; }
            if (audit.tier() != d.tier) problem("drive", "its tier is " + audit.tier() + ", not " + d.tier);
            if (audit.unlock() != d.unlock) problem("drive", "its unlock is " + audit.unlock() + ", not " + d.unlock);
            List<String> found = engines.stream().map(e -> e.design().id()).sorted().toList();
            if (!found.equals(d.engines)) problem("drive", "its engines are " + found + ", not " + d.engines);
            int stores = Stream.of(HullStats.Part.BUNKER, HullStats.Part.OIL_TANK, HullStats.Part.CRYSTAL_RACK).mapToInt(p -> audit.parts().getOrDefault(p, 0)).sum();
            if (stores < d.stores) problem("drive", stores + " fuel stores, not " + d.stores);
            int cannons = audit.parts().getOrDefault(HullStats.Part.CANNON, 0);
            if (cannons != d.cannons) problem("drive", cannons + " cannons, not " + d.cannons);
            Map<NozzleJob, Integer> jets = PatternAudit.nozzles(id, json);
            List<Integer> blown = List.of(jets.getOrDefault(NozzleJob.MAIN, 0), jets.getOrDefault(NozzleJob.SIDE, 0), jets.getOrDefault(NozzleJob.LIFT, 0));
            if (!blown.equals(List.of(d.aft, d.side, d.lift))) problem("drive", "its jets blow aft / to the sides / down " + blown + ", not " + List.of(d.aft, d.side, d.lift));
            double thrust = PatternAudit.thrust(id, json), whole = engines.stream().mapToDouble(e -> e.design().thrust()).sum(), speed = PatternAudit.topSpeed(id, json);
            if (thrust < whole - 1e-9) problem("drive", "its jets pass a thrust of " + thrust + " of its engines' " + whole);
            if (speed < d.speed - .05) problem("drive", String.format(Locale.ROOT, "it makes %.1f blocks a second, not %.1f: it is too heavy for its thrust", speed, d.speed));
            double climb = ShipPattern.climbRate(audit.mass(), audit.lift(), d.lift, true);
            if (climb < d.climb) problem("lift", String.format(Locale.ROOT, "it climbs at %.2f blocks a second, not %.2f: it needs more lift or less weight", climb, d.climb));
            if (audit.lift() < audit.mass() + d.pods * POD) problem("lift", "it cannot lift " + d.pods + " cargo pods besides itself");
        }

        // ---- A player can gather it: a dock starts no build with one block missing ----

        /**
         * Every block of a ship players build can be had in Survival, none takes hours to age, only the big ships ask for a few that come from
         * an ocean monument, and none asks for a mountain of quartz, counted in the pieces a player mines. The coal burners of the first two
         * docks are a crew's first ships, in packs that open the Nether long after them too, so the Overworld has all they are made of; an oil
         * burner's own engine takes the Nether. The server spawns the pirates, so they may use anything.
         */
        void gathered() {
            if (audit.unlock() == NPC) return;
            int aged = 0, far = 0, quartz = 0;
            Set<String> nobodys = new TreeSet<>(), beyond = new TreeSet<>();
            for (String text : cells.values()) {
                String name = name(text);
                if (NOBODYS.stream().anyMatch(name::contains) || name.equals("light")) nobodys.add(name);
                if (BEYOND.stream().anyMatch(name::contains)) beyond.add(name);
                if (AGED.stream().anyMatch(name::contains)) aged++;
                if (FAR.stream().anyMatch(name::contains)) far++;
                if (name.contains("quartz")) quartz += name.endsWith("_stairs") ? 6 : name.endsWith("_slab") ? 2 : 4;
            }
            int few = switch (audit.tier()) { case SCOUT, BRIG -> 0; case CRUISER, DREADNOUGHT -> 40; };
            int much = switch (audit.tier()) { case SCOUT -> 300; case BRIG -> 1_600; case CRUISER -> 2_000; case DREADNOUGHT -> 3_200; };
            if (!nobodys.isEmpty()) problem("cost", "a player in Survival cannot gather, or hardly ever, " + nobodys);
            boolean first = audit.tier().compareTo(BRIG) <= 0 && !id.endsWith("_steam") && engines.stream().allMatch(e -> Set.of(SMALL, MEDIUM).contains(e.design().id()));
            if (first && !beyond.isEmpty()) problem("cost", "it is one of a crew's first ships, and " + beyond + " come from the Nether or the End");
            if (aged > 0) problem("cost", aged + " blocks are exposed, weathered or oxidized copper, which a player waits hours for: use wood, stone or fresh copper of that color");
            if (far > few) problem("cost", far + " blocks are prismarine or sea lanterns, over the " + few + " a ship of its tier may ask for");
            if (quartz > much) problem("cost", "it takes " + quartz + " pieces of quartz, over the " + much + " of its tier: lay whole white blocks in wool or white concrete");
        }

        /** No hatch lies in a floor over a ladder: aboard a flying ship only the rungs themselves can be climbed, so the way up ends a block short of the floor. */
        void hatches() {
            cells.forEach((p, text) -> {
                if (name(text).endsWith("_trapdoor") && text.contains("half=top") && CrewWalk.climbs(cells.getOrDefault(p.below(), "")))
                    problem("hatch", text + " at " + p + " lies in the floor over a ladder, and nobody can climb through it in flight: run the rungs up through the hole instead");
            });
        }

        // ---- A ship with skids lands on them, and every bunk can be slept in ----

        /**
         * On flat ground nothing but what the game lets touch down meets the ground as early as the skids do. Any other block there makes
         * every landing a crash, though the skids have the helm offer one.
         */
        void lands() {
            int sole = Integer.MAX_VALUE;
            for (Map.Entry<BlockPos, String> e : cells.entrySet()) if (PatternAudit.tag("skydock:skids").contains(idOf(e.getValue()))) sole = Math.min(sole, e.getKey().getY());
            List<BlockPos> under = new ArrayList<>();
            for (Map.Entry<BlockPos, String> e : cells.entrySet()) {
                if (PatternAudit.tag("skydock:landing_contacts").contains(idOf(e.getValue()))) continue;
                VoxelShape body = shape(e.getValue()).getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                if (sole != Integer.MAX_VALUE && !body.isEmpty() && e.getKey().getY() + body.min(Direction.Axis.Y) <= sole) under.add(e.getKey());
            }
            if (!under.isEmpty()) problem("landing", under.size() + " blocks touch the ground with the skids, so she crashes where she should land: " + some(under));
        }

        /** The game lets nobody lie down under a whole block, over the pillow or over the foot. */
        void beds() {
            List<BlockPos> shut = new ArrayList<>();
            cells.forEach((p, text) -> {
                if (name(text).endsWith("_bed") && text.contains("part=head") && (smothers(cells.get(p.above())) || smothers(cells.get(otherHalf(p, text).above())))) shut.add(p);
            });
            if (!shut.isEmpty()) problem("bed", shut.size() + " beds lie under a whole block, and nobody can sleep there: " + some(shut));
        }

        /** Whether a block would smother a sleeper: any whole one that is not glass. */
        private static boolean smothers(String text) {
            return text != null && (text.startsWith("minecraft:") ? PatternJson.state(text).isSuffocating(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) : CUBES.contains(name(text)) && !name(text).equals("canopy_glass"));
        }

        // ---- Nothing changes by itself while the dock builds it: a build cancels on any changed block ----

        void settled() {
            Map<BlockPos, BlockState> shapes = new HashMap<>(), core = new HashMap<>(), all = new HashMap<>();
            cells.forEach((p, text) -> {
                shapes.put(p, shape(text));
                BlockState held = text.startsWith("minecraft:") ? PatternJson.state(text) : holds(text);
                all.put(p, held);
                if (!decorations.contains(p)) core.put(p, held);
            });
            LevelAccessor shaped = world(shapes), full = world(all), bare = world(core);
            cells.forEach((p, text) -> {
                if (!text.startsWith("minecraft:")) return;
                if (NEVER.contains(idOf(text))) { problem("settled", text + " at " + p + " is never shipped"); return; }
                BlockState state = PatternJson.state(text);
                if (state.isRandomlyTicking()) problem("settled", text + " at " + p + " changes on a random tick while the dock builds it");
                if (!state.getFluidState().isEmpty()) problem("settled", text + " at " + p + " holds a fluid");
                if (state.getBlock() instanceof FallingBlock && (!core.containsKey(p.below()) || FallingBlock.isFree(core.get(p.below())))) problem("settled", text + " at " + p + " falls");
                if (rooted(state, p, decorations.contains(p) ? all : core)) return;
                if (!state.canSurvive(decorations.contains(p) ? full : bare, p))
                    problem("settled", text + " at " + p + " has nothing to hold it (below " + cells.get(p.below()) + ")" + (decorations.contains(p) ? "" : ", counting only what is not a decoration"));
                BlockState now = Block.updateFromNeighbourShapes(state, shaped, p);
                if (state.getBlock() instanceof LeavesBlock) now = state.setValue(LeavesBlock.DISTANCE, distance(shapes, p));
                if (now != state && !railing(p)) problem("settled", text + " at " + p + " turns into " + now + " beside its neighbors");
                if (state.getBlock() instanceof BaseRailBlock) for (Direction d : Direction.Plane.HORIZONTAL) for (int up = -1; up <= 1; up++)
                    if (all.get(p.relative(d).above(up)) instanceof BlockState next && next.getBlock() instanceof BaseRailBlock && !(leads(state, d) && leads(next, d.getOpposite())))
                        problem("settled", text + " at " + p + " lies beside the rail at " + p.relative(d).above(up) + " but does not lead to it: the game joins any two as it lays them");
            });
        }

        // ---- No storm is drawn to a ship in her berth: the game sends every bolt within 128 blocks to a rod with nothing above it ----

        void storm() {
            if (audit.unlock() == NPC) return;
            Map<BlockPos, Integer> tops = new HashMap<>();
            for (BlockPos p : cells.keySet()) tops.merge(p.atY(0), p.getY(), Math::max);
            List<BlockPos> rods = cells.entrySet().stream().filter(e -> idOf(e.getValue()).equals("minecraft:lightning_rod")).map(Map.Entry::getKey).filter(p -> tops.get(p.atY(0)) == p.getY()).toList();
            if (!rods.isEmpty()) problem("storm", "lightning strikes the ship in her berth through the rods at " + some(rods));
        }

        /** Whether a flower or a bush stands in soil: tests bind no tags, so the game's own check would find no soil under any of them. */
        private boolean rooted(BlockState state, BlockPos p, Map<BlockPos, BlockState> held) {
            return state.getBlock() instanceof BushBlock && !(state.getBlock() instanceof DoublePlantBlock)
                    && held.containsKey(p.below()) && PatternAudit.tag("minecraft:dirt").contains(idOf(cells.get(p.below())));
        }

        /** A vanilla fence's arms toward Skydock blocks are left to the refresh, as PatternAudit leaves them. */
        private boolean railing(BlockPos p) { return PatternAudit.tag("minecraft:fences").contains(idOf(cells.get(p))); }

        private static boolean leads(BlockState rail, Direction side) {
            String shape = rail.getValue(((BaseRailBlock) rail.getBlock()).getShapeProperty()).getSerializedName();
            return shape.contains(side.getName()) || shape.startsWith("ascending") && shape.contains(side.getOpposite().getName());
        }

        /** A leaf's distance from the nearest log as the game counts it. Tests bind no tags, so a log is known by its name. */
        private int distance(Map<BlockPos, BlockState> shapes, BlockPos p) {
            int best = 7;
            for (Direction d : Direction.values()) {
                BlockState n = shapes.get(p.relative(d));
                if (n == null) continue;
                best = Math.min(best, PatternAudit.tag("minecraft:logs").contains(idOf(cells.get(p.relative(d)))) ? 1 : LeavesBlock.getOptionalDistanceAt(n).orElse(7) + 1);
            }
            return best;
        }

        // ---- Smoke, draws, light and gardens ----

        void smoke() {
            for (PatternAudit.Engine e : engines) for (BlockPos at : CivilShipsAuditTest.smokeCells(e)) for (BlockPos q : cells.keySet())
                if (q.getX() == at.getX() && q.getZ() == at.getZ() && q.getY() >= at.getY()) {
                    problem("smoke", "the " + e.design().id() + " at " + e.controller() + " puffs its smoke at " + at + " under " + cells.get(q) + " at " + q);
                    break;
                }
        }

        void draws() {
            for (String text : cells.values()) if (DreadnoughtShipsAuditTest.ANIMATED.contains(idOf(text))) partDraws++;
            partDraws += DreadnoughtShipsAuditTest.ENGINE_PIECES * engines.size();
            if (partDraws > PART_BUDGET) problem("draws", partDraws + " moving parts a frame, over " + PART_BUDGET);
            for (String text : cells.values()) {
                if (!text.startsWith("minecraft:")) continue;
                BlockState state = PatternJson.state(text);
                if (state.getRenderShape() != RenderShape.MODEL && !(state.isAir()) || state.getBlock() instanceof EntityBlock && !state.is(Blocks.BARREL) && !quiet(state)) entityDraws++;
            }
            int cap = switch (audit.tier()) { case SCOUT -> 12; case BRIG -> 24; case CRUISER -> 40; case DREADNOUGHT -> 60; };
            if (entityDraws > cap) problem("draws", entityDraws + " chests, beds, banners and signs are drawn each frame, over " + cap);
        }

        /** A block entity with no renderer of its own. */
        private static boolean quiet(BlockState s) {
            return s.is(Blocks.FURNACE) || s.is(Blocks.BLAST_FURNACE) || s.is(Blocks.SMOKER) || s.is(Blocks.HOPPER) || s.is(Blocks.DISPENSER) || s.is(Blocks.DROPPER)
                    || s.is(Blocks.JUKEBOX) || s.is(Blocks.BREWING_STAND) || s.is(Blocks.COMPARATOR) || s.is(Blocks.DAYLIGHT_DETECTOR) || s.is(Blocks.CHISELED_BOOKSHELF) || s.is(Blocks.LECTERN)
                    || !(s.getBlock() instanceof BaseEntityBlock);
        }

        /** Every cell's light, from the hull's own lamps and from the sky, as vanilla's light engine spreads it. */
        private Map<BlockPos, Integer> lamplight, daylight;

        /**
         * No covered floor aboard is left without lamplight, counting only lamps that are part of the hull, since a player may leave the
         * decorations out.
         */
        void lit() {
            Map<BlockPos, BlockState> light = new HashMap<>();
            cells.forEach((p, text) -> { if (!decorations.contains(p)) light.put(p, lamp(text)); });
            Map<BlockPos, Integer> lamps = new HashMap<>(), sky = new HashMap<>();
            light.forEach((p, s) -> { if (s.getLightEmission() > 0) lamps.put(p, s.getLightEmission()); });
            int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, 0};
            for (BlockPos p : light.keySet()) {
                box[0] = Math.min(box[0], p.getX()); box[1] = Math.min(box[1], p.getZ());
                box[2] = Math.max(box[2], p.getX()); box[3] = Math.max(box[3], p.getZ()); box[4] = Math.max(box[4], p.getY());
            }
            for (int x = box[0] - 1; x <= box[2] + 1; x++) for (int z = box[1] - 1; z <= box[3] + 1; z++) for (int y = box[4] + 1; y >= -1; y--) {
                BlockPos p = new BlockPos(x, y, z);
                if (y <= box[4] && shut(light, p.above(), Direction.DOWN)) break;
                sky.put(p, 15);
            }
            lamplight = spread(light, lamps, box);
            Set<BlockPos> open = new HashSet<>(sky.keySet());
            daylight = spread(light, sky, box);
            List<BlockPos> dark = new ArrayList<>();
            for (BlockPos floor : light.keySet()) {
                BlockPos feet = floor.above();
                if (cells.containsKey(feet) || cells.containsKey(feet.above()) || open.contains(feet) || lamplight.getOrDefault(feet, 0) > 0) continue;
                if (light.get(floor).isValidSpawn(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, EntityType.ZOMBIE)) dark.add(feet);
            }
            if (!dark.isEmpty()) problem("dark", dark.size() + " covered floor cells get no lamplight from the hull's own lamps, so monsters spawn there: " + some(dark));
        }

        /** Whether light cannot pass from {@code from} to the cell beside it, as the light engine reads two block states. */
        private static boolean shut(Map<BlockPos, BlockState> light, BlockPos from, Direction d) {
            BlockState a = light.get(from), b = light.get(from.relative(d));
            if (b != null && b.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) >= 15) return true;
            return Shapes.faceShapeOccludes(face(a, d), face(b, d.getOpposite()));
        }

        private static VoxelShape face(BlockState s, Direction d) {
            return s != null && s.canOcclude() && s.useShapeForLightOcclusion() ? s.getFaceOcclusionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, d) : Shapes.empty();
        }

        private static Map<BlockPos, Integer> spread(Map<BlockPos, BlockState> light, Map<BlockPos, Integer> best, int[] box) {
            List<ArrayDeque<BlockPos>> queues = new ArrayList<>();
            for (int i = 0; i < 16; i++) queues.add(new ArrayDeque<>());
            best.forEach((p, level) -> queues.get(level).add(p));
            for (int level = 15; level > 1; level--) for (BlockPos p; (p = queues.get(level).poll()) != null; ) {
                if (best.get(p) != level) continue;
                for (Direction d : Direction.values()) {
                    BlockPos n = p.relative(d);
                    if (best.getOrDefault(n, 0) >= level - 1 || n.getX() < box[0] - 1 || n.getX() > box[2] + 1 || n.getZ() < box[1] - 1 || n.getZ() > box[3] + 1 || n.getY() < -1 || n.getY() > box[4] + 1 || shut(light, p, d)) continue;
                    best.put(n, level - 1);
                    queues.get(level - 1).add(n);
                }
            }
            return best;
        }

        /** Every garden bed gets the light crops grow in, 9 of it, from the sky or the hull's own lamps; nether wart needs none. */
        void gardens() {
            List<BlockPos> dim = new ArrayList<>();
            cells.forEach((p, text) -> {
                if (!SOIL.contains(idOf(text))) return;
                String above = cells.get(p.above());
                if (above != null && !decorations.contains(p.above()) && !clear(above)) return;   // a floor or a planter's core, not a bed
                plots.add(p);
                if (!idOf(text).equals("minecraft:soul_sand") && Math.max(lamplight.getOrDefault(p.above(), 0), daylight.getOrDefault(p.above(), 0)) < 9) dim.add(p);
            });
            if (!dim.isEmpty()) problem("garden", dim.size() + " garden beds get less than the light of 9 that crops grow in: " + some(dim));
        }

        /** Whether sky light passes a block going down. */
        private static boolean clear(String text) {
            if (!text.startsWith("minecraft:")) return !CUBES.contains(name(text)) && !text.startsWith("skydock:steam_engine") && !text.startsWith("skydock:turbine_engine") && !text.startsWith("skydock:aether_engine")
                    || text.startsWith("skydock:canopy_glass") || text.startsWith("skydock:brass_porthole");
            BlockState s = PatternJson.state(text);
            return !s.canOcclude() || !s.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && !s.useShapeForLightOcclusion();
        }

        void sides() {
            double centre = 0;
            int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
            for (BlockPos p : cells.keySet()) if (!decorations.contains(p)) { lo = Math.min(lo, p.getX()); hi = Math.max(hi, p.getX()); }
            centre = (lo + hi + 1) / 2.0;
            int east = 0, west = 0;
            for (Map.Entry<BlockPos, String> e : cells.entrySet()) {
                String text = e.getValue();
                double x = e.getKey().getX() + .5;
                if (text.startsWith("skydock:running_light") && text.contains("color=red") && x >= centre) problem("lights", "a red running light at " + e.getKey() + " is not to port (low x)");
                if (text.startsWith("skydock:running_light") && text.contains("color=green") && x <= centre) problem("lights", "a green running light at " + e.getKey() + " is not to starboard (high x)");
                if (name(text).endsWith("_jet") && text.contains("facing=east")) east++;
                if (name(text).endsWith("_jet") && text.contains("facing=west")) west++;
                if (text.startsWith("skydock:instrument_panel")) {
                    BlockPos wall = e.getKey().relative(facing(text).getOpposite());
                    if (!cells.containsKey(wall) || !shape(cells.get(wall)).isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, facing(text))) problem("panel", "the instrument panel at " + e.getKey() + " has no full block behind it at " + wall);
                }
            }
            if (east != west) problem("jets", east + " side jets blow east and " + west + " west; they come in pairs");
        }

        // ---- The guns ----

        /**
         * Every cannon can be worked: a crew cell with head room behind its breech, an open port two high before it, no shot across its arc of
         * 45 degrees either way into its own ship, and a gunner who sees out over that arc from 10 degrees up to 20 down.
         */
        void guns() {
            for (Map.Entry<BlockPos, String> e : cells.entrySet()) {
                if (!e.getValue().startsWith("skydock:aether_cannon")) continue;
                BlockPos gun = e.getKey();
                Direction out = facing(e.getValue());
                BlockPos crew = gun.relative(out.getOpposite());
                if (cells.containsKey(crew) || cells.containsKey(crew.above())) { problem("guns", "the cannon at " + gun + " has no room for its gunner at " + crew); continue; }
                if (!cells.containsKey(crew.below()) || decorations.contains(crew.below())) problem("guns", "the gunner of the cannon at " + gun + " has no floor");
                for (BlockPos port : List.of(gun.relative(out), gun.above(), gun.above().relative(out)))
                    if (cells.containsKey(port)) problem("guns", "the port of the cannon at " + gun + " is closed by " + cells.get(port) + " at " + port);
                String hit = shot(gun, out);
                if (hit != null) problem("guns", "the cannon at " + gun + " fires into " + hit);
                String seen = blind(gun, out, crew);
                if (seen != null) problem("guns", "the gunner of the cannon at " + gun + " looks into " + seen);
            }
        }

        private String shot(BlockPos gun, Direction out) {
            Vec3 muzzle = Vec3.atCenterOf(gun).add(Vec3.atLowerCornerOf(out.getNormal()).scale(.5));
            for (int yaw = -45; yaw <= 45; yaw += 5) {
                double angle = Math.toRadians(out.toYRot() + yaw);
                Vec3 step = new Vec3(-Math.sin(angle), 0, Math.cos(angle)).scale(.1);
                for (int i = 1; i <= 480; i++) {
                    BlockPos q = BlockPos.containing(muzzle.add(step.scale(i)));
                    if (!q.equals(gun) && cells.containsKey(q)) return cells.get(q) + " at " + q + ", " + yaw + " degrees off its bore";
                }
            }
            return null;
        }

        private String blind(BlockPos gun, Direction out, BlockPos crew) {
            Vec3 eye = new Vec3(crew.getX() + .5, crew.getY() + EYE, crew.getZ() + .5), ahead = Vec3.atLowerCornerOf(out.getNormal());
            for (int yaw = -45; yaw <= 45; yaw += 5) for (int pitch = -10; pitch <= 20; pitch += 5) {
                Vec3 step = Vec3.directionFromRotation(pitch, out.toYRot() + yaw).scale(.05);
                for (int i = 1; i <= 960; i++) {
                    Vec3 at = eye.add(step.scale(i));
                    if (pitch != 0 && at.subtract(Vec3.atCenterOf(gun)).dot(ahead) > 1) break;
                    BlockPos q = BlockPos.containing(at);
                    if (cells.containsKey(q)) return cells.get(q) + " at " + q + ", " + yaw + " degrees off the bore and " + pitch + " down";
                }
            }
            return null;
        }

        // ---- The crew's walk ----

        /**
         * The crew walks from the helm through every shut door to everything there is to use aboard, and comes down to the ground beside the dock.
         * Nobody boards a pirate from the ground.
         */
        void walk() {
            BlockPos helm = null;
            for (Map.Entry<BlockPos, String> e : cells.entrySet()) if (e.getValue().startsWith("skydock:helm")) helm = e.getKey();
            if (helm == null) return;
            CrewWalk crew = new CrewWalk(cells);
            if (!crew.from(helm)) { problem("walk", "nobody can stand beside the helm at " + some(List.of(helm))); return; }
            Map<String, List<BlockPos>> missed = new TreeMap<>();
            cells.forEach((p, text) -> {
                String name = station(text);
                if (name != null && !p.equals(LURES.get(id)) && !crew.reaches(p, name.equals("cannon") ? GUNNER : REACH) && !(name.endsWith(" bed") && crew.reaches(otherHalf(p, text), REACH)))
                    missed.computeIfAbsent(name, k -> new ArrayList<>()).add(p);
                if (name(text).endsWith("_door") && text.contains("half=lower") && text.contains("open=false") && !crew.passes(p)) missed.computeIfAbsent("far side of a door", k -> new ArrayList<>()).add(p);
                if (idOf(text).equals("minecraft:chest") && lids(cells.get(p.above()))) problem("walk", "the chest at " + some(List.of(p)) + " cannot open under " + cells.get(p.above()));
            });
            for (BlockPos p : plots) if (!crew.tends(p, REACH)) missed.computeIfAbsent("garden bed", k -> new ArrayList<>()).add(p);
            missed.forEach((name, at) -> problem("walk", "the crew cannot get from the helm to " + at.size() + " " + name + ": " + some(at)));
            if (audit.unlock() != NPC && !new CrewWalk(cells).boards(helm)) problem("aboard", "no way aboard from the ground beside the dock, a block under the hull: no step, rope ladder or net from there leads to the helm, and a boarding ramp stays up until the ship has flown and moored");
            for (BlockPos ramp : new CrewWalk(cells).idleRamps(helm)) problem("aboard", "nobody gets from the helm down the boarding ramp at " + some(List.of(ramp)));
            cells.forEach((p, block) -> {
                if (block.startsWith("skydock:boarding_ramp") && p.getY() > RampGeometry.MAX * RampGeometry.RISE - 1) problem("aboard", "the boarding ramp at " + some(List.of(p)) + " hangs too high to reach the ground in the ship's own dock");
            });
        }

        private static BlockPos otherHalf(BlockPos p, String bed) { return p.relative(bed.contains("part=foot") ? facing(bed) : facing(bed).getOpposite()); }

        /** Whether a block over a chest keeps it shut: any whole one that is not glass. */
        private static boolean lids(String above) {
            if (above == null) return false;
            return above.startsWith("minecraft:") ? PatternJson.state(above).isRedstoneConductor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) : CUBES.contains(name(above)) && !name(above).equals("canopy_glass");
        }
    }

    // ---- What blocks are ----

    /** What the crew uses at a block, or null when nothing. */
    private static String station(String text) {
        String id = idOf(text);
        if (id.startsWith("skydock:")) return switch (name(text)) {
            case "helm", "engine_telegraph", "chart_table", "mooring_clamp", "searchlight", "seat", "steam_engine_controls", "turbine_engine_controls", "aether_engine_breech",
                 "fuel_bunker", "oil_tank", "crystal_rack", "boarding_ramp", "ships_bell" -> name(text).replace('_', ' ');
            case "aether_cannon" -> "cannon";
            default -> null;
        };
        if (id.endsWith("_bed") || id.endsWith("anvil")) return id.substring(10).replace('_', ' ');
        return switch (id.substring(10)) {
            case "barrel", "chest", "furnace", "blast_furnace", "smoker", "crafting_table", "smithing_table", "cartography_table", "fletching_table", "loom", "stonecutter", "grindstone",
                 "composter", "lectern", "jukebox", "note_block", "brewing_stand", "enchanting_table", "bell", "hopper", "ender_chest" -> id.substring(10).replace('_', ' ');
            default -> null;
        };
    }

    /** A block as its neighbors' shapes see it. */
    private static BlockState shape(String text) {
        if (text.startsWith("minecraft:")) return PatternJson.state(text);
        String name = name(text);
        if (name.equals("timber_railing")) return PatternJson.state(text.replace("skydock:timber_railing", "minecraft:oak_fence"));
        if (CUBES.contains(name) || name.endsWith("_jet") || name.endsWith("_controls") || name.endsWith("_breech")) return Blocks.STONE.defaultBlockState();
        return Blocks.BREWING_STAND.defaultBlockState();
    }

    /** A Skydock block as a lantern, a carpet or a sign beside it sees it: solid, unless it is thin rigging or a thin pipe. */
    private static BlockState holds(String text) {
        return Set.of("rope_net", "rope_ladder", "running_light", "nameplate", "speed_pennant", "signal_flag", "steam_pipe", "aether_conduit", "brass_conduit").contains(name(text)) ? Blocks.TORCH.defaultBlockState()
                : name(text).equals("timber_railing") ? PatternJson.state(text.replace("skydock:timber_railing", "minecraft:oak_fence")) : Blocks.STONE.defaultBlockState();
    }

    /** A block as light and spawning monsters see it. */
    private static BlockState lamp(String text) {
        if (text.startsWith("minecraft:")) return PatternJson.state(text);
        return switch (name(text)) {
            case "brass_lantern" -> Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 12);
            case "lift_cell" -> Blocks.SLIME_BLOCK.defaultBlockState();
            case "riveted_plating", "aether_envelope", "armour_plate", "fuel_bunker", "ballast" -> Blocks.STONE.defaultBlockState();
            default -> Blocks.IRON_BARS.defaultBlockState();
        };
    }

    private static Direction facing(String text) {
        Direction d = Direction.byName(String.valueOf(PatternAudit.property(text, "facing")));
        return d == null ? Direction.NORTH : d;
    }

    private static String idOf(String text) { return text.contains("[") ? text.substring(0, text.indexOf('[')) : text; }
    static String name(String text) { String id = idOf(text); return id.substring(id.indexOf(':') + 1); }
    static String some(Collection<BlockPos> at) {
        List<BlockPos> sorted = at.stream().sorted((a, b) -> a.getY() != b.getY() ? a.getY() - b.getY() : a.getZ() != b.getZ() ? a.getZ() - b.getZ() : a.getX() - b.getX()).toList();
        StringBuilder out = new StringBuilder();
        for (BlockPos p : sorted.subList(0, Math.min(12, sorted.size()))) out.append(out.isEmpty() ? "" : " ").append('(').append(p.getX()).append(',').append(p.getY()).append(',').append(p.getZ()).append(')');
        return out + (sorted.size() > 12 ? " ..." : "");
    }

    /** A world of just these cells, enough for a block to be asked about its neighbors. */
    private static LevelAccessor world(Map<BlockPos, BlockState> cells) {
        BlockState air = Blocks.AIR.defaultBlockState();
        return (LevelAccessor) Proxy.newProxyInstance(FleetRules.class.getClassLoader(), new Class<?>[] {LevelAccessor.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getBlockState" -> cells.getOrDefault((BlockPos) args[0], air);
            case "getFluidState" -> Fluids.EMPTY.defaultFluidState();
            case "getRawBrightness", "getMaxLocalRawBrightness" -> 15;
            case "canSeeSky", "hasChunkAt" -> true;
            case "getMinBuildHeight" -> -64;
            case "getHeight" -> 384;
            case "scheduleTick" -> null;
            default -> {
                if (method.isDefault()) yield InvocationHandler.invokeDefault(proxy, method, args);
                Class<?> type = method.getReturnType();
                yield type == boolean.class ? (Object) false : type == int.class ? (Object) 0 : type == long.class ? (Object) 0L : type == float.class ? (Object) 0f : type == double.class ? (Object) 0.0 : null;
            }
        });
    }
}
