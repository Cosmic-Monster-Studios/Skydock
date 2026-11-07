package dev.skydock.ship;

import dev.skydock.block.EngineKind;
import dev.skydock.block.EngineTier;
import dev.skydock.data.MassTable;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.Set;

/** Vanilla blocks standing in for Skydock's, which tests never register: the built-in test palette plus three parts. */
public final class StandIns {
    public static final BlockState WOOL = Blocks.WHITE_WOOL.defaultBlockState(), PLANKS = Blocks.OAK_PLANKS.defaultBlockState(),
            LANTERN = Blocks.LANTERN.defaultBlockState(), ENGINE = Blocks.PISTON.defaultBlockState(), AETHER = Blocks.SMOKER.defaultBlockState(),
            FIN = Blocks.IRON_TRAPDOOR.defaultBlockState(), STABILISER = Blocks.ENCHANTING_TABLE.defaultBlockState(),
            NOZZLE = Blocks.DISPENSER.defaultBlockState();
    private static final Set<Block> DECORATIONS = Set.of(Blocks.LANTERN, Blocks.CYAN_WOOL, Blocks.OAK_FENCE, Blocks.CYAN_BANNER);
    private static final Map<Block, EngineTier> ENGINES = Map.of(Blocks.PISTON, EngineTier.BRASS, Blocks.STICKY_PISTON, EngineTier.COMPOUND,
            Blocks.BLAST_FURNACE, EngineTier.TURBINE, Blocks.SMOKER, EngineTier.AETHER);
    private static final Map<HullStats.Part, Block> PARTS = Map.of(HullStats.Part.RUDDER, Blocks.IRON_TRAPDOOR,
            HullStats.Part.STABILISER, Blocks.ENCHANTING_TABLE, HullStats.Part.NOZZLE, Blocks.DISPENSER);
    public static final HullStats.Classifier CLASSIFIER = new HullStats.Classifier() {
        public boolean decoration(BlockState s) { return DECORATIONS.contains(s.getBlock()); }
        public boolean liftCell(BlockState s) { return s.is(Blocks.WHITE_WOOL); }
        public boolean engine(BlockState s) { return ENGINES.containsKey(s.getBlock()); }
        public boolean counts(BlockState s, HullStats.Part p) { return s.is(PARTS.getOrDefault(p, Blocks.AIR)); }
        public double mass(BlockState s) { return MassTable.mass(s); }
        public double lift(BlockState s) { return liftCell(s) ? 1000 : 0; }
        public EngineKind kind(BlockState s) { return EngineKind.of(tier(s)); }
        public double thrust(BlockState s) { return tier(s).thrustMultiplier; }
        public double maxSpeed(BlockState s) { return tier(s).maxSpeed; }
        public Direction nozzleFacing(BlockState s) { return s.is(Blocks.DISPENSER) ? s.getValue(DispenserBlock.FACING) : null; }
    };

    private StandIns() {}

    private static EngineTier tier(BlockState s) { return ENGINES.getOrDefault(s.getBlock(), EngineTier.BRASS); }
    /** A nozzle stand-in blowing the given way in the north frame. */
    public static BlockState nozzle(Direction blows) { return NOZZLE.setValue(DispenserBlock.FACING, blows); }
}
