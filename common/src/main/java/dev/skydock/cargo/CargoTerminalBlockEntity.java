package dev.skydock.cargo;

import dev.skydock.block.SkydockBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A terminal generated with an outpost carries {@code PadOffset}, the pad centre relative to the block for a terminal facing north,
 * rotated here with the block. On its first server tick after every load it checks that it is registered, registering itself if not
 * (a crash can save its chunk but not the cargo file), and it spawns two villagers on the pad, once. A hand-placed terminal has its
 * pad 5 blocks in front and joins the network only through {@code /skydock cargo terminal place}. A harbour master is the same block
 * entity: one generated with a harbour carries {@code Harbour} and never spawns villagers (they would walk off the platform), and any
 * harbour master block, generated or placed by hand, registers as a harbour.
 */
public final class CargoTerminalBlockEntity extends BlockEntity {
    static final BlockPos HAND_PLACED_OFFSET = new BlockPos(0, 0, -5);
    private BlockPos padOffset;
    private boolean spawnedVillagers;
    /** Whether this terminal generated with a sky harbour (NBT {@code Harbour}, written when true). */
    private boolean harbour;
    /** Transient: whether the registry was checked since this terminal loaded. */
    private boolean checked;
    public CargoTerminalBlockEntity(BlockPos pos, BlockState state) { super(SkydockBlocks.CARGO_TERMINAL_ENTITY.get(), pos, state); }

    /** Forgets the outpost pad offset, so the terminal is a plain hand-placed one. */
    public void clearPad() { if (padOffset != null) { padOffset = null; setChanged(); } }
    /** Whether this terminal generated with an outpost (it carries a pad offset), rather than being placed by hand. */
    public boolean fromOutpost() { return padOffset != null; }
    /** The pad centre in world coordinates. */
    public BlockPos pad() { return pad(worldPosition, getBlockState().getValue(HorizontalDirectionalBlock.FACING), padOffset); }
    static BlockPos pad(BlockPos pos, Direction facing, BlockPos offset) { return pos.offset((offset == null ? HAND_PLACED_OFFSET : offset).rotate(rotationFromNorth(facing))); }
    private static Rotation rotationFromNorth(Direction facing) {
        return switch (facing) { case EAST -> Rotation.CLOCKWISE_90; case SOUTH -> Rotation.CLOCKWISE_180; case WEST -> Rotation.COUNTERCLOCKWISE_90; default -> Rotation.NONE; };
    }

    /** Only a generated terminal (one with a pad offset) ticks: to check its registration once per load, and to spawn its villagers once ever. */
    /** The kind this terminal registers as: a harbour when it generated with one or is a harbour master block. */
    public CargoSavedData.TerminalKind kind() { return kindOf(harbour, getBlockState().is(SkydockBlocks.HARBOUR_MASTER.get())); }
    static CargoSavedData.TerminalKind kindOf(boolean harbourFlag, boolean harbourBlock) {
        return harbourFlag || harbourBlock ? CargoSavedData.TerminalKind.HARBOUR : CargoSavedData.TerminalKind.OUTPOST;
    }
    /** Only an outpost terminal that has not yet spawned its two villagers wants them. */
    static boolean wantsVillagers(boolean harbour, boolean spawned) { return !harbour && !spawned; }

    static boolean needsTick(boolean checked, boolean spawnedVillagers, BlockPos padOffset) { return padOffset != null && !(checked && spawnedVillagers); }

    public static void serverTick(Level level, BlockPos pos, BlockState state, CargoTerminalBlockEntity terminal) {
        boolean wantsVillagers = wantsVillagers(terminal.kind() == CargoSavedData.TerminalKind.HARBOUR, terminal.spawnedVillagers);
        if (!needsTick(terminal.checked, !wantsVillagers, terminal.padOffset) || !(level instanceof ServerLevel server)) return;
        BlockPos pad = terminal.pad();
        if (!terminal.checked) { CargoSavedData.get(server.getServer()).ensureTerminal(GlobalPos.of(level.dimension(), pos), pad, terminal.kind()); terminal.checked = true; }
        if (wantsVillagers) { terminal.spawnVillagers(server, pad, state.getValue(HorizontalDirectionalBlock.FACING)); terminal.spawnedVillagers = true; terminal.setChanged(); }
    }

    private void spawnVillagers(ServerLevel level, BlockPos pad, Direction facing) {
        BlockPos edge = pad.relative(facing.getOpposite(), 3);
        for (int side : new int[] {-2, 2}) {
            Villager villager = EntityType.VILLAGER.create(level);
            if (villager == null) continue;
            BlockPos at = edge.relative(facing.getClockWise(), side);
            villager.moveTo(at.getX() + .5, at.getY(), at.getZ() + .5, facing.toYRot(), 0);
            villager.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.STRUCTURE, null);
            villager.setPersistenceRequired();
            level.addFreshEntityWithPassengers(villager);
        }
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (padOffset != null) tag.putIntArray("PadOffset", new int[] {padOffset.getX(), padOffset.getY(), padOffset.getZ()});
        tag.putBoolean("SpawnedVillagers", spawnedVillagers);
        if (harbour) tag.putBoolean("Harbour", true);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int[] offset = tag.contains("PadOffset", Tag.TAG_INT_ARRAY) ? tag.getIntArray("PadOffset") : new int[0];
        padOffset = offset.length == 3 ? new BlockPos(offset[0], offset[1], offset[2]) : null;
        spawnedVillagers = tag.getBoolean("SpawnedVillagers");
        harbour = tag.getBoolean("Harbour");
    }
}
