package dev.skydock.part;

import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipEdits;
import dev.skydock.ship.ShipManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.Vec3;

/**
 * A heavy gunmetal plate, a full cube. Cannon hits dent it ({@link #DENTS}, shown on the plate) and the fourth hit breaks it; the
 * Shipwright's Hammer on a dented plate aboard mends one dent for one iron ingot, free in Creative. A broken plate drops a plain plate.
 */
public final class ArmourPlateBlock extends Block {
    public static final IntegerProperty DENTS = IntegerProperty.create("dents", 0, 3);

    /** What the hammer does on a plate. */
    public enum Mend { FALL_THROUGH, NEEDS_INGOT, MENDED }

    public ArmourPlateBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(DENTS, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(DENTS); }

    /** The dents after one more hit, or -1 when the hit is the fourth and breaks the plate. */
    public static int afterHit(int dents) { return dents >= 3 ? -1 : dents + 1; }

    /** The dents after one mend; never fewer than none. */
    public static int afterMend(int dents) { return Math.max(0, dents - 1); }

    /** An undented plate takes the hammer's normal repair; outside Creative a mend needs an iron ingot. */
    static Mend mendOutcome(int dents, boolean creative, boolean hasIngot) {
        if (dents <= 0) return Mend.FALL_THROUGH;
        if (!creative && !hasIngot) return Mend.NEEDS_INGOT;
        return Mend.MENDED;
    }

    /**
     * The hammer on the plate at {@code local} aboard {@code ship}. False when the plate has no dent, so the caller goes on to the
     * normal hammer repair; true otherwise. A refused hull edit spends nothing.
     */
    public static boolean mend(ServerPlayer player, Ship ship, BlockPos local) {
        BlockState state = ship.state(local);
        if (!state.hasProperty(DENTS)) return false;
        int dents = state.getValue(DENTS);
        boolean creative = player.getAbilities().instabuild;
        Inventory inventory = player.getInventory();
        int ingot = ingotSlot(inventory);
        switch (mendOutcome(dents, creative, ingot >= 0)) {
            case FALL_THROUGH -> { return false; }
            case NEEDS_INGOT -> { ShipManager.tell(player, "message.skydock.armour_needs_ingot"); return true; }
            case MENDED -> {
                int left = afterMend(dents);
                if (!ShipEdits.setState(player.getServer(), ship, local, state.setValue(DENTS, left))) return true;
                if (!creative) inventory.getItem(ingot).shrink(1);
                ServerLevel world = player.getServer().getLevel(ship.dimension);
                if (world != null) {
                    Vec3 at = ship.blockToWorld(Vec3.atCenterOf(local));
                    world.playSound(null, at.x, at.y, at.z, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 1f, 1f);
                }
                ShipManager.tell(player, "message.skydock.armour_mended", left);
                return true;
            }
        }
        return true;
    }

    /** The first inventory slot holding an iron ingot, or -1. */
    private static int ingotSlot(Inventory inventory) {
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && stack.is(Items.IRON_INGOT)) return i;
        }
        return -1;
    }
}
