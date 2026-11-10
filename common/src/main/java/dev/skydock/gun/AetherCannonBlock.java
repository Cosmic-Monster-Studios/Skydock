package dev.skydock.gun;

import com.mojang.serialization.MapCodec;
import dev.skydock.block.DeviceBlock;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.menu.DeviceMenu;
import dev.skydock.ship.ShipManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A brass deck cannon on a turntable mount. Its barrel points where the placer looked; it holds one stack of Aether Charges and fires only aboard a launched ship. */
public final class AetherCannonBlock extends HorizontalDirectionalBlock implements EntityBlock {
    private static final VoxelShape SHAPE = box(1, 0, 1, 15, 12, 15);
    public AetherCannonBlock(Properties props) { super(props); registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)); }
    @Override protected MapCodec<AetherCannonBlock> codec() { return MapCodec.unit(this); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING, context.getHorizontalDirection()); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new CannonBlockEntity(pos, state); }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(SkydockBlocks.AETHER_CHARGE.get())) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof CannonBlockEntity cannon) tellLoaded(sp, cannon.load(stack, sp.getAbilities().instabuild));
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer sp) {
            if (player.isShiftKeyDown()) DeviceMenu.openGround(sp, pos, DeviceBlock.Kind.CANNON, level.getBlockEntity(pos) instanceof CannonBlockEntity cannon ? cannon.charges() : 0, 0);
            else ShipManager.deviceOnGround(sp, DeviceBlock.Kind.CANNON, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof CannonBlockEntity cannon) Containers.dropContents(level, pos, cannon);
        super.onRemove(state, level, pos, next, moved);
    }
    /** Tells the player how many charges went in, or that the cannon is full. */
    public static void tellLoaded(ServerPlayer player, int loaded) {
        if (loaded > 0) ShipManager.tell(player, "message.skydock.cannon_loaded", loaded);
        else ShipManager.tell(player, "message.skydock.cannon_full");
    }
}
