package dev.skydock.part;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import dev.skydock.block.DockBlockEntity;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipManager;
import dev.skydock.ship.ShipNames;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A brass plate on the side of a wall that shows its ship's name. */
public final class NameplateBlock extends HorizontalDirectionalBlock implements EntityBlock {
    private static final MapCodec<NameplateBlock> CODEC = simpleCodec(NameplateBlock::new);
    private static final VoxelShape NORTH = box(1, 4, 15, 15, 12, 16), EAST = box(0, 4, 1, 1, 12, 15), SOUTH = box(1, 4, 0, 15, 12, 1), WEST = box(15, 4, 1, 16, 12, 15);

    public NameplateBlock(Properties props) { super(props); registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)); }
    @Override protected MapCodec<NameplateBlock> codec() { return CODEC; }
    /** The plate faces the side it was placed on, or back at the player when placed on a floor or ceiling. */
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction clicked = context.getClickedFace();
        return defaultBlockState().setValue(FACING, clicked.getAxis().isHorizontal() ? clicked : context.getHorizontalDirection().getOpposite());
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) { case EAST -> EAST; case SOUTH -> SOUTH; case WEST -> WEST; default -> NORTH; };
    }
    /**
     * A plate placed in a named dock's berth takes the dock's name at once; one placed aboard a hull in the shipyard takes the ship's,
     * so it keeps the name when the hull redocks.
     */
    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!(level instanceof ServerLevel server) || !(level.getBlockEntity(pos) instanceof NameplateBlockEntity plate)) return;
        if (level.dimension().equals(ShipManager.SHIPYARD)) {
            Ship ship = ShipManager.byYard(server.getServer(), pos);
            if (ship != null && !ship.name.isEmpty()) plate.setShipName(ship.name);
            return;
        }
        ShipNames.dockAt(server, pos).map(DockBlockEntity::shipName).filter(name -> !name.isEmpty()).ifPresent(plate::setShipName);
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new NameplateBlockEntity(pos, state); }
}
