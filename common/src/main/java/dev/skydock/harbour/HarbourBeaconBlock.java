package dev.skydock.harbour;

import com.mojang.serialization.MapCodec;
import dev.skydock.block.PartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A harbour's beacon: a violet lantern on an enamel pedestal, whose beam a part renderer draws upward. It cannot be broken in survival. */
public final class HarbourBeaconBlock extends Block implements EntityBlock {
    public static final MapCodec<HarbourBeaconBlock> CODEC = simpleCodec(HarbourBeaconBlock::new);
    /** The pedestal, gallery and lantern, as authored. */
    private static final VoxelShape SHAPE = box(2, 0, 2, 14, 16, 14);

    public HarbourBeaconBlock(Properties props) { super(props); }
    @Override protected MapCodec<HarbourBeaconBlock> codec() { return CODEC; }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new PartBlockEntity(pos, state); }
}
