package dev.skydock.data;

import dev.skydock.block.Era;
import dev.skydock.engine.DriveNetworks;
import dev.skydock.engine.EngineDesign;
import dev.skydock.engine.EngineShape;
import dev.skydock.engine.EngineShape.Role;
import dev.skydock.engine.NozzleBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The vanilla blocks the built-in test palette puts where the game puts engines, ducts, jets and fuel stores, written out here rather
 * than read from the code under test. None of them is a hull furnishing: each design has its own controller, each era its own body,
 * duct, jet and store blocks.
 */
final class BuiltInStandIns {
    static final Map<Block, EngineDesign> CONTROLLERS = Map.of(
            Blocks.LOOM, design("steam_engine_small"), Blocks.STONECUTTER, design("steam_engine_medium"),
            Blocks.BEEHIVE, design("turbine_engine_medium"), Blocks.CARVED_PUMPKIN, design("turbine_engine_large"),
            Blocks.JACK_O_LANTERN, design("aether_engine_large"));
    static final Map<Era, Map<Role, Block>> BODIES = Map.of(
            Era.STEAM, Map.of(Role.CASING, Blocks.STONE_BRICKS, Role.WORKING, Blocks.MOSSY_STONE_BRICKS, Role.OUTLET, Blocks.CHISELED_STONE_BRICKS),
            Era.TURBINE, Map.of(Role.CASING, Blocks.DEEPSLATE_BRICKS, Role.WORKING, Blocks.DEEPSLATE_TILES, Role.OUTLET, Blocks.CHISELED_DEEPSLATE),
            Era.AETHER, Map.of(Role.CASING, Blocks.QUARTZ_BRICKS, Role.WORKING, Blocks.SMOOTH_QUARTZ, Role.OUTLET, Blocks.CHISELED_QUARTZ_BLOCK));
    static final Map<Era, Block> DUCTS = Map.of(Era.STEAM, Blocks.CHAIN, Era.TURBINE, Blocks.IRON_BARS, Era.AETHER, Blocks.LIGHTNING_ROD);
    static final Map<Era, Block> JETS = Map.of(Era.STEAM, Blocks.DISPENSER, Era.TURBINE, Blocks.DROPPER, Era.AETHER, Blocks.OBSERVER);
    static final Map<Era, Block> STORES = Map.of(Era.STEAM, Blocks.SMITHING_TABLE, Era.TURBINE, Blocks.CAULDRON, Era.AETHER, Blocks.CHISELED_BOOKSHELF);
    /** The shipped masses of the duct, jet and store of each era ({@code skydock_mass/default.json}). */
    private static final Map<Era, double[]> MASSES = Map.of(Era.STEAM, new double[] {20, 60, 60}, Era.TURBINE, new double[] {30, 80, 600},
            Era.AETHER, new double[] {15, 60, 80});

    private BuiltInStandIns() {}

    private static EngineDesign design(String id) { return EngineDesign.byId(id).orElseThrow(); }

    static Era eraOf(Map<Era, Block> blocks, BlockState s) {
        for (Map.Entry<Era, Block> e : blocks.entrySet()) if (s.is(e.getValue())) return e.getKey();
        return null;
    }

    static boolean body(BlockState s) {
        for (Map<Role, Block> roles : BODIES.values()) if (roles.containsValue(s.getBlock())) return true;
        return false;
    }

    /**
     * A cell's mass as the game weighs it: a controller carries its whole engine's design mass and the body cells none, so the sum over
     * a pattern is its mass whichever era's blocks stand in; ducts, jets and stores weigh as shipped; anything else as {@link MassTable}.
     */
    static double mass(BlockState s) {
        EngineDesign design = CONTROLLERS.get(s.getBlock());
        if (design != null) return design.mass();
        if (body(s)) return 0;
        Era era;
        if ((era = eraOf(DUCTS, s)) != null) return MASSES.get(era)[0];
        if ((era = eraOf(JETS, s)) != null) return MASSES.get(era)[1];
        if ((era = eraOf(STORES, s)) != null) return MASSES.get(era)[2];
        return MassTable.mass(s);
    }

    /** What the duct flood sees in the stand-ins: the same rules as the game's blocks. */
    static final DriveNetworks.Kinds KINDS = new DriveNetworks.Kinds() {
        public Era duct(BlockState s) { return eraOf(DUCTS, s); }
        public Era nozzle(BlockState s) { return eraOf(JETS, s); }
        public Direction blows(BlockState s) { return nozzle(s) == null ? null : s.getValue(BlockStateProperties.FACING); }
        public double capacity(BlockState s) { Era era = nozzle(s); return era == null ? 0 : NozzleBlock.capacity(era); }
        public Era outlet(BlockState s) {
            for (Map.Entry<Era, Map<Role, Block>> e : BODIES.entrySet()) if (s.is(e.getValue().get(Role.OUTLET))) return e.getKey();
            return null;
        }
        public Engine engine(BlockPos pos, BlockState s) {
            EngineDesign design = CONTROLLERS.get(s.getBlock());
            if (design == null) return null;
            EngineShape shape = EngineShape.of(design);
            Direction facing = s.getValue(BlockStateProperties.HORIZONTAL_FACING);
            List<BlockPos> outlets = new ArrayList<>();
            for (EngineShape.Cell c : shape.cells()) if (c.role() == Role.OUTLET) outlets.add(shape.world(pos, facing, c));
            return new Engine(design.era(), design.thrust(), outlets);
        }
    };

    /** A pattern's duct networks with its decorations aboard, so a lantern or railing in front of a jet blocks it. */
    static DriveNetworks networks(ShipPattern pattern) {
        Map<BlockPos, BlockState> hull = new java.util.HashMap<>();
        for (ShipPattern.Block cell : pattern.included(true)) hull.put(cell.pos(), cell.state());
        AABB bounds = pattern.bounds(false);
        return DriveNetworks.build(hull, p -> hull.getOrDefault(p, Blocks.AIR.defaultBlockState()), bounds, KINDS);
    }

    /** The controller stand-ins of a pattern, by position. */
    static Map<BlockPos, EngineDesign> controllers(ShipPattern pattern) {
        Map<BlockPos, EngineDesign> found = new java.util.LinkedHashMap<>();
        for (ShipPattern.Block cell : pattern.blocks()) {
            EngineDesign design = CONTROLLERS.get(cell.state().getBlock());
            if (design != null) found.put(cell.pos(), design);
        }
        return found;
    }

    /** The engines each built-in carries: its tier's, or two steam mediums on a Cruiser steam twin. */
    static List<EngineDesign> expectedEngines(ShipPattern pattern) {
        String path = pattern.id().getPath();
        if (path.endsWith("_steam")) return List.of(design("steam_engine_medium"), design("steam_engine_medium"));
        return List.of(switch (pattern.tier()) {
            case SCOUT -> design("steam_engine_small");
            case BRIG -> design("steam_engine_medium");
            case CRUISER -> design("turbine_engine_large");
            case DREADNOUGHT -> design("aether_engine_large");
        });
    }

    /**
     * A shipped pattern file with its Skydock blocks swapped for these stand-ins: each controller for its design's, each body cell for its
     * role's, ducts, jets and stores for their era's, lift cells for wool, the helm for a lectern and anything else Skydock for stone.
     */
    static ShipPattern parseShipped(String name) {
        com.google.gson.JsonObject json;
        try { json = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/data/skydock/skydock_patterns/" + name + ".json"))).getAsJsonObject(); }
        catch (java.io.IOException e) { throw new AssertionError(name + " unreadable", e); }
        com.google.gson.JsonObject palette = json.getAsJsonObject("palette");
        for (String key : palette.keySet()) palette.addProperty(key, standIn(palette.get(key).getAsString()));
        return PatternJson.parse(net.minecraft.resources.ResourceLocation.parse("skydock:" + name), json, PatternJson::state, s -> s.is(Blocks.LECTERN));
    }

    private static String standIn(String state) {
        if (!state.startsWith("skydock:")) return state;
        String id = state.split("\\[")[0].substring("skydock:".length());
        Map<String, String> props = new java.util.HashMap<>();
        if (state.contains("[")) for (String kv : state.substring(state.indexOf('[') + 1, state.length() - 1).split(",")) props.put(kv.split("=")[0], kv.split("=")[1]);
        String facing = props.get("facing");
        java.util.function.Function<Block, String> named = b -> net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).toString();
        if (id.equals("helm")) return "minecraft:lectern[facing=" + facing + "]";
        if (id.equals("lift_cell")) return "minecraft:white_wool";
        for (Era era : Era.values()) {
            String era_ = era.name().toLowerCase(java.util.Locale.ROOT);
            String controls = era == Era.AETHER ? "aether_engine_breech" : era_ + "_engine_controls";
            if (id.equals(controls)) {
                EngineDesign design = EngineDesign.forController(era, Integer.parseInt(props.get("formed")));
                Block block = CONTROLLERS.entrySet().stream().filter(e -> e.getValue().equals(design)).findFirst().orElseThrow().getKey();
                return named.apply(block) + "[facing=" + facing + "]";
            }
        }
        java.util.Optional<EngineDesign> design = EngineDesign.byId(id);
        if (design.isPresent()) {
            Role role = EngineShape.of(design.get()).cells().get(Integer.parseInt(props.get("cell"))).role();
            return named.apply(BODIES.get(design.get().era()).get(role));
        }
        String[][] machinery = {{"steam_pipe", "exhaust_trunk", "aether_conduit"}, {"steam_jet", "exhaust_jet", "aether_jet"}, {"fuel_bunker", "oil_tank", "crystal_rack"}};
        List<Map<Era, Block>> blocks = List.of(DUCTS, JETS, STORES);
        for (int kind = 0; kind < 3; kind++) for (int e = 0; e < 3; e++) if (id.equals(machinery[kind][e])) {
            Block block = blocks.get(kind).get(Era.values()[e]);
            return named.apply(block) + (kind == 1 ? "[facing=" + facing + "]" : "");
        }
        return "minecraft:stone";
    }

    /** Whether a pattern holds a turbine controller stand-in. */
    static boolean hasTurbine(ShipPattern pattern) {
        return pattern.blocks().stream().anyMatch(cell -> {
            EngineDesign design = CONTROLLERS.get(cell.state().getBlock());
            return design != null && design.era() == Era.TURBINE;
        });
    }
}
