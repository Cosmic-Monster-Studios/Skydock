package dev.skydock.engine;

import com.mojang.serialization.MapCodec;
import dev.architectury.hooks.fluid.FluidBucketHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import dev.skydock.block.SkydockBlocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;
import java.util.Locale;

/** A drum of fuel oil aboard a ship; its sight glass looks out along {@code FACING}, toward whoever placed it. */
public final class OilTankBlock extends HorizontalDirectionalBlock implements EntityBlock {
    /** One bucket, in millibuckets. */
    static final int BUCKET = 1000;

    public OilTankBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override protected MapCodec<OilTankBlock> codec() { return MapCodec.unit(this); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new OilTankBlockEntity(pos, state); }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != SkydockBlocks.OIL_TANK_ENTITY.get()) return null;
        return (tickLevel, pos, tickState, entity) -> {
            if (entity instanceof OilTankBlockEntity tank) tank.serverTick();
        };
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                                        InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof BucketItem)) return super.useItemOn(stack, state, level, pos, player, hand, hit);
        OilStore tank = level.getBlockEntity(pos) instanceof OilTankBlockEntity entity ? entity.oilStore() : null;
        return useBucket(tank, stack, level, pos, player, hand);
    }

    /**
     * A bucket used on an oil store: a full bucket of a fuel oil pours in 1,000 mB when all of it fits and leaves an empty bucket (in
     * creative the full bucket stays, as vanilla pours), and into a turbine controller also sounds its refuel cue; an empty bucket takes 1,000 mB when the store holds that much of an oil that
     * has a bucket. Nothing is ever taken in part. Both sides claim the use for an empty bucket or a bucket of a tagged fuel oil, so the
     * bucket never also places or scoops fluid beside the block, and the server decides what happens; any other bucket (water, say)
     * passes and is placed against the face as usual.
     */
    static ItemInteractionResult useBucket(OilStore tank, ItemStack stack, Level level, BlockPos pos, Player player, InteractionHand hand) {
        if (!(stack.getItem() instanceof BucketItem bucket)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        Fluid poured = FluidBucketHooks.getFluid(bucket);
        if (!claims(poured)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (tank == null) return ItemInteractionResult.CONSUME;
        if (poured == Fluids.EMPTY) {
            Fluid held = tank.fluid();
            Item filled = held.getBucket();
            if (filled == Items.AIR || tank.drain(BUCKET, true) != BUCKET) return ItemInteractionResult.CONSUME;
            tank.drain(BUCKET, false);
            player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(filled)));
            level.playSound(null, pos, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 1, 1);
        } else {
            if (tank.fill(poured, BUCKET, true) != BUCKET) return ItemInteractionResult.CONSUME;
            tank.fill(poured, BUCKET, false);
            player.setItemInHand(hand, BucketItem.getEmptySuccessItem(stack, player));
            level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 1, 1);
            // A turbine's own tank also sounds its refuel cue.
            if (level.getBlockEntity(pos) instanceof EngineControllerBlockEntity engine) engine.refuelled(BUCKET, false);
        }
        BlockState state = level.getBlockState(pos);
        level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        return ItemInteractionResult.CONSUME;
    }

    /** A use with anything but a bucket reads the tank to the player, above the hotbar. */
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (level.getBlockEntity(pos) instanceof OilTankBlockEntity tank) player.displayClientMessage(reading(tank), true);
        return InteractionResult.CONSUME;
    }

    /** What {@code tank} holds, as a use reads it out: its oil's name and its amount against its capacity, or that it is empty. */
    static Component reading(OilStore tank) {
        String capacity = thousands(tank.capacity());
        if (tank.amount() <= 0 || tank.fluid() == Fluids.EMPTY) return Component.translatable("message.skydock.oil_tank_empty", capacity);
        return Component.translatable("message.skydock.oil_tank_level", name(tank.fluid()), thousands(tank.amount()), capacity);
    }

    private static String thousands(int mb) { return String.format(Locale.ROOT, "%,d", mb); }

    /** A fluid's name: its block's, else its bucket's, else plain "Oil", since the loader's own fluid names are out of this module's reach. */
    private static Component name(Fluid fluid) {
        Block block = fluid.defaultFluidState().createLegacyBlock().getBlock();
        if (block != Blocks.AIR) return block.getName();
        Item bucket = fluid.getBucket();
        if (bucket != Items.AIR) return bucket.getDescription();
        return Component.translatable("message.skydock.oil_tank_unnamed");
    }

    /**
     * Whether a bucket of {@code poured} is one an oil store deals with: empty, or holding a fluid in the fuel-oil tag. Read from the
     * tag alone, which the client has too, so both sides agree.
     */
    static boolean claims(Fluid poured) {
        return poured == Fluids.EMPTY || FuelOils.tagged.test(FluidTank.source(poured));
    }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        FuelOils.tooltip(tooltip);
    }
}
