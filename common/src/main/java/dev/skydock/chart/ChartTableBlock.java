package dev.skydock.chart;

import com.mojang.serialization.MapCodec;
import dev.architectury.registry.menu.MenuRegistry;
import dev.skydock.cargo.CargoService;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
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

import java.util.UUID;

/** A slanted desk holding a ship's chart; it faces whoever places it, its low edge toward them. */
public final class ChartTableBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<ChartTableBlock> CODEC = simpleCodec(ChartTableBlock::new);
    static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 14, 16);
    public ChartTableBlock(Properties properties) { super(properties); registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)); }
    @Override protected MapCodec<ChartTableBlock> codec() { return CODEC; }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new ChartTableBlockEntity(pos, state); }
    /** Opens the table's chart. Aboard, the hull calls this with the shipyard level and cell, and only a flying ship's table opens. */
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer serverPlayer) || !(level.getBlockEntity(pos) instanceof ChartTableBlockEntity table)) return InteractionResult.PASS;
        UUID shipId = null; BlockPos local = pos.immutable();
        if (level.dimension().equals(ShipManager.SHIPYARD)) {
            Ship ship = ShipManager.byYard(serverPlayer.server, pos);
            if (ship == null || !ship.phase.equals("active")) return InteractionResult.PASS;
            shipId = ship.id; local = pos.subtract(ship.yard);
        }
        UUID chart = table.mintChartId();
        ChartIndex.use(serverPlayer.server, chart);
        UUID ship = shipId; BlockPos cell = local;
        MenuRegistry.openExtendedMenu(serverPlayer, new SimpleMenuProvider((id, inventory, ignored) -> new ChartMenu(id, inventory, serverPlayer, ship, cell, chart), getName()),
                buffer -> ChartMenu.write(buffer, ship, cell, chart));
        if (serverPlayer.containerMenu instanceof ChartMenu menu) { CargoService.sync(serverPlayer); ChartNetwork.opened(serverPlayer, menu); }
        return InteractionResult.SUCCESS;
    }
}
