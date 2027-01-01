package dev.skydock.ship;

import dev.skydock.block.EngineKind;
import dev.skydock.block.EngineTier;
import dev.skydock.data.MassTable;
import dev.skydock.engine.EngineDesign;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.Map;
import java.util.Set;

/**
 * Vanilla blocks standing in for Skydock's, which tests never register: the blocks a shipped ship is parsed with in a test, plus three
 * parts. The old engines stand as pistons, blast furnaces and smokers; the multiblock engines of the built-ins as one controller block per
 * design (a loom, a stonecutter, a beehive, a carved pumpkin, a jack o'lantern) with per-era body blocks, and their ducts, jets and fuel
 * stores as the blocks {@code BuiltInStandIns} names.
 */
public final class StandIns {
    public static final BlockState WOOL = Blocks.WHITE_WOOL.defaultBlockState(), PLANKS = Blocks.OAK_PLANKS.defaultBlockState(),
            LANTERN = Blocks.LANTERN.defaultBlockState(), ENGINE = Blocks.PISTON.defaultBlockState(), AETHER = Blocks.SMOKER.defaultBlockState(),
            FIN = Blocks.IRON_TRAPDOOR.defaultBlockState(), STABILISER = Blocks.ENCHANTING_TABLE.defaultBlockState(),
            NOZZLE = Blocks.DISPENSER.defaultBlockState();
    private static final Set<Block> DECORATIONS = Set.of(Blocks.LANTERN, Blocks.CYAN_WOOL, Blocks.OAK_FENCE, Blocks.CYAN_BANNER);
    private static final Map<Block, EngineTier> ENGINES = Map.of(Blocks.PISTON, EngineTier.BRASS, Blocks.STICKY_PISTON, EngineTier.COMPOUND,
            Blocks.BLAST_FURNACE, EngineTier.TURBINE, Blocks.SMOKER, EngineTier.AETHER);
    private static final Map<Block, EngineDesign> DESIGNS = Map.of(Blocks.LOOM, design("steam_engine_small"), Blocks.STONECUTTER, design("steam_engine_medium"),
            Blocks.BEEHIVE, design("turbine_engine_medium"), Blocks.CARVED_PUMPKIN, design("turbine_engine_large"), Blocks.JACK_O_LANTERN, design("aether_engine_large"));
    private static final Set<Block> BODIES = Set.of(Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS,
            Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_TILES, Blocks.CHISELED_DEEPSLATE, Blocks.QUARTZ_BRICKS, Blocks.SMOOTH_QUARTZ, Blocks.CHISELED_QUARTZ_BLOCK);
    private static final Map<HullStats.Part, Set<Block>> PARTS = Map.of(HullStats.Part.RUDDER, Set.of(Blocks.IRON_TRAPDOOR),
            HullStats.Part.STABILISER, Set.of(Blocks.ENCHANTING_TABLE), HullStats.Part.NOZZLE, Set.of(Blocks.DISPENSER, Blocks.DROPPER, Blocks.OBSERVER),
            HullStats.Part.DUCT, Set.of(Blocks.CHAIN, Blocks.IRON_BARS, Blocks.LIGHTNING_ROD), HullStats.Part.BUNKER, Set.of(Blocks.SMITHING_TABLE),
            HullStats.Part.OIL_TANK, Set.of(Blocks.CAULDRON), HullStats.Part.CRYSTAL_RACK, Set.of(Blocks.CHISELED_BOOKSHELF));
    public static final HullStats.Classifier CLASSIFIER = new HullStats.Classifier() {
        public boolean decoration(BlockState s) { return DECORATIONS.contains(s.getBlock()); }
        public boolean liftCell(BlockState s) { return s.is(Blocks.WHITE_WOOL); }
        public boolean engine(BlockState s) { return ENGINES.containsKey(s.getBlock()) || DESIGNS.containsKey(s.getBlock()); }
        public boolean counts(BlockState s, HullStats.Part p) { return PARTS.getOrDefault(p, Set.of()).contains(s.getBlock()); }
        public double mass(BlockState s) { return MassTable.mass(s); }
        public double lift(BlockState s) { return liftCell(s) ? 1000 : 0; }
        public EngineKind kind(BlockState s) { EngineDesign d = DESIGNS.get(s.getBlock()); return d != null ? d.kind() : EngineKind.of(tier(s)); }
        public double thrust(BlockState s) { EngineDesign d = DESIGNS.get(s.getBlock()); return d != null ? d.thrust() : tier(s).thrustMultiplier; }
        public double maxSpeed(BlockState s) { EngineDesign d = DESIGNS.get(s.getBlock()); return d != null ? d.maxSpeed() : tier(s).maxSpeed; }
        public Direction nozzleFacing(BlockState s) {
            return counts(s, HullStats.Part.NOZZLE) ? s.getValue(BlockStateProperties.FACING) : null;
        }
        public boolean machinery(BlockState s) { return DESIGNS.containsKey(s.getBlock()) || BODIES.contains(s.getBlock()); }
    };

    private StandIns() {}

    private static EngineDesign design(String id) { return EngineDesign.byId(id).orElseThrow(); }
    private static EngineTier tier(BlockState s) { return ENGINES.getOrDefault(s.getBlock(), EngineTier.BRASS); }
    /** A nozzle stand-in blowing the given way in the north frame. */
    public static BlockState nozzle(Direction blows) { return NOZZLE.setValue(DispenserBlock.FACING, blows); }
}
