package dev.skydock.part;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

import java.util.Optional;

/** A hull plate that takes paint: dye turns it one of seven enamels, a sponge strips it back to brass. Aboard, the click is handled by the ship. */
public final class RivetedPlatingBlock extends Block {
    public static final EnumProperty<PlatingColor> COLOR = EnumProperty.create("color", PlatingColor.class);

    public RivetedPlatingBlock() { this(BlockBehaviour.Properties.of().strength(4).sound(SoundType.METAL)); }
    public RivetedPlatingBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(COLOR, PlatingColor.BRASS));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(COLOR); }

    /** The sound of a paint click: a sponge soaks, a dye stains. */
    public static SoundEvent paintSound(ItemStack held) { return held.is(Items.SPONGE) || held.is(Items.WET_SPONGE) ? SoundEvents.SPONGE_ABSORB : SoundEvents.DYE_USE; }

    @Override protected ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos, Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        Optional<PlatingColor> paint = PlatingColor.paint(held, state.getValue(COLOR));
        if (paint.isEmpty()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(COLOR, paint.get()), Block.UPDATE_ALL);
            level.playSound(null, pos, paintSound(held), SoundSource.BLOCKS, 1f, 1f);
            if (PlatingColor.spends(held, player.getAbilities().instabuild)) held.shrink(1);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
