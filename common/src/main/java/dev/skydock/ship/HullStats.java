package dev.skydock.ship;

import dev.skydock.block.EngineKind;
import dev.skydock.block.EngineTier;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.data.MassTable;
import dev.skydock.engine.EngineControllerBlock;
import dev.skydock.engine.EngineDesign;
import net.minecraft.core.Direction;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** One per-cell pass over a hull, behind ShipManager.refresh, DockValidation.scan, ShipPattern.stats and PodLoading.place. */
public final class HullStats {
    public enum Part {
        RUDDER, STABILISER, BUNKER, ENVELOPE, SKID, CANNON, ARMOUR, OIL_TANK, CRYSTAL_RACK, DUCT, NOZZLE;

        public TagKey<Block> tag() {
            return switch (this) {
                case RUDDER -> SkydockBlocks.RUDDERS;
                case STABILISER -> SkydockBlocks.STABILISERS;
                case BUNKER -> SkydockBlocks.FUEL_BUNKERS;
                case ENVELOPE -> SkydockBlocks.ENVELOPES;
                case SKID -> SkydockBlocks.SKIDS;
                case CANNON -> SkydockBlocks.CANNONS;
                case ARMOUR -> SkydockBlocks.ARMOUR;
                case OIL_TANK -> SkydockBlocks.OIL_TANKS;
                case CRYSTAL_RACK -> SkydockBlocks.CRYSTAL_RACKS;
                case DUCT -> SkydockBlocks.DUCTS;
                case NOZZLE -> SkydockBlocks.NOZZLES;
            };
        }
    }

    /** What a block is to a hull; tests pass vanilla stand-ins, the game passes {@link #TAGS}. */
    public interface Classifier {
        boolean decoration(BlockState s);
        boolean liftCell(BlockState s);
        boolean engine(BlockState s);
        boolean counts(BlockState s, Part p);
        double mass(BlockState s);
        double lift(BlockState s);
        EngineKind kind(BlockState s);
        double thrust(BlockState s);
        double maxSpeed(BlockState s);
        /** The way a nozzle blows, or null for any other block. */
        Direction nozzleFacing(BlockState s);
        /** A cell of a formed engine: it adds its mass and lift but bears no structure and counts as no part. */
        default boolean machinery(BlockState s) { return false; }

        Classifier TAGS = new Tags();
    }

    private static final class Tags implements Classifier {
        @Override public boolean decoration(BlockState s) { return s.is(SkydockBlocks.DECORATIONS); }
        @Override public boolean liftCell(BlockState s) { return s.is(SkydockBlocks.LIFT_CELLS); }
        @Override public boolean engine(BlockState s) { return s.is(SkydockBlocks.ENGINES) || EngineControllerBlock.design(s) != null; }
        @Override public boolean counts(BlockState s, Part p) { return s.is(p.tag()); }
        @Override public double mass(BlockState s) { return MassTable.mass(s); }
        @Override public double lift(BlockState s) { return MassTable.liftOf(s); }
        @Override public EngineKind kind(BlockState s) {
            EngineDesign design = EngineControllerBlock.design(s);
            return design != null ? design.kind() : EngineKind.of(EngineTier.from(s));
        }
        @Override public double thrust(BlockState s) {
            EngineDesign design = EngineControllerBlock.design(s);
            return design != null ? design.thrust() : EngineTier.from(s).thrustMultiplier;
        }
        @Override public double maxSpeed(BlockState s) {
            EngineDesign design = EngineControllerBlock.design(s);
            return design != null ? design.maxSpeed() : EngineTier.from(s).maxSpeed;
        }
        @Override public boolean machinery(BlockState s) { return s.is(SkydockBlocks.ENGINE_BODIES) || EngineControllerBlock.design(s) != null; }
        @Override public Direction nozzleFacing(BlockState s) {
            return s.is(SkydockBlocks.NOZZLES) && s.hasProperty(BlockStateProperties.FACING) ? s.getValue(BlockStateProperties.FACING) : null;
        }
    }

    private final Classifier classifier;
    private static final Part[] PARTS = Part.values();
    private final int[] parts = new int[PARTS.length];
    private final int[] nozzles = new int[NozzleJob.values().length];
    private int blocks, structural, liftSources, engines;
    private double mass, lift, power, maxSpeed;

    public HullStats(Classifier classifier) {
        this.classifier = classifier;
    }

    /** Each state is added unflagged. */
    public static HullStats of(Iterable<BlockState> states, Classifier classifier) {
        HullStats stats = new HullStats(classifier);
        for (BlockState state : states) stats.add(state, false);
        return stats;
    }

    public void add(BlockState state, boolean decorationFlagged) {
        if (state.isAir()) return;
        blocks++;
        if (classifier.engine(state)) {
            engines++;
            power += classifier.thrust(state);
            maxSpeed = Math.max(maxSpeed, classifier.maxSpeed(state));
        }
        if (decorationFlagged || classifier.decoration(state)) return;
        mass += classifier.mass(state);
        double cellLift = classifier.lift(state);
        lift += cellLift;
        if (cellLift > 0) liftSources++;
        if (classifier.machinery(state)) return;
        structural++;
        for (Part part : PARTS) if (classifier.counts(state, part)) parts[part.ordinal()]++;
        Direction facing = classifier.nozzleFacing(state);
        if (facing != null) nozzles[NozzleJob.of(facing).ordinal()]++;
    }

    public int blocks() { return blocks; }
    public int structural() { return structural; }
    public int liftSources() { return liftSources; }
    public int engines() { return engines; }
    public double mass() { return mass; }
    public double lift() { return lift; }
    public double power() { return power; }
    public double maxSpeed() { return maxSpeed; }
    public int count(Part part) { return parts[part.ordinal()]; }
    public int nozzles(NozzleJob job) { return nozzles[job.ordinal()]; }
    /** Structural blocks the lift sources can carry. */
    public long support(int blocksPerCell) { return (long) liftSources * blocksPerCell; }
}
