package dev.skydock.part;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;

/**
 * Canopy Glass as a block, a slab and stairs. Touching canopy pieces hide the faces between them, but a boundary face hides only where
 * the neighbour's face covers all of it, so a slab beside a full block or stairs never leaves a hole in the pane. Slabs and stairs keep
 * vanilla shapes, placement, rotation, mirroring and waterlogging.
 */
public final class CanopyGlass {
    private CanopyGlass() {}

    /** Every canopy block: the pieces whose touching faces hide each other. */
    public interface Piece {}

    /** Whether {@code self}'s face toward {@code direction} is hidden: only against another canopy piece whose face covers all of it. */
    public static boolean hides(BlockState self, BlockState adjacent, Direction direction, boolean adjacentIsCanopy) {
        return adjacentIsCanopy && Shapes.blockOccudes(self.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO),
                adjacent.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO), direction);
    }

    public static final class Full extends TransparentBlock implements Piece {
        public Full(Properties properties) { super(properties); }
        @Override protected MapCodec<Full> codec() { return MapCodec.unit(this); }
        @Override protected boolean skipRendering(BlockState state, BlockState adjacent, Direction direction) {
            return hides(state, adjacent, direction, adjacent.getBlock() instanceof Piece) || super.skipRendering(state, adjacent, direction);
        }
    }

    public static final class Slab extends SlabBlock implements Piece {
        public Slab(Properties properties) { super(properties); }
        @Override public MapCodec<Slab> codec() { return MapCodec.unit(this); }
        @Override protected boolean skipRendering(BlockState state, BlockState adjacent, Direction direction) {
            return hides(state, adjacent, direction, adjacent.getBlock() instanceof Piece) || super.skipRendering(state, adjacent, direction);
        }
    }

    public static final class Stairs extends StairBlock implements Piece {
        public Stairs(BlockState base, Properties properties) { super(base, properties); }
        @Override public MapCodec<Stairs> codec() { return MapCodec.unit(this); }
        @Override protected boolean skipRendering(BlockState state, BlockState adjacent, Direction direction) {
            return hides(state, adjacent, direction, adjacent.getBlock() instanceof Piece) || super.skipRendering(state, adjacent, direction);
        }
    }
}
