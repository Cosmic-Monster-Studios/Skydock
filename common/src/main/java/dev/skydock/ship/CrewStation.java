package dev.skydock.ship;

import dev.skydock.gun.AetherCannonBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Where the hull carries a crew member who sits in or mans a cell through {@link Ship#seated}: a seat holds its sitter at the cell
 * centre, a cannon's crew stands on the floor of the cell behind its breech, which must be clear with head room above it.
 */
public final class CrewStation {
    private static final Vec3 SEAT = new Vec3(.5, .5, .5);
    private static final Predicate<BlockState> CANNON = s -> s.getBlock() instanceof AetherCannonBlock;
    private CrewStation() {}

    /** The carried position from the cell's lower corner for a crew member at a cell holding {@code state}. */
    public static Vec3 offset(BlockState state) { return offset(state, CANNON); }
    /** As {@link #offset(BlockState)} with {@code cannon} telling a cannon; never throws, since the carry calls it every tick on both sides. */
    static Vec3 offset(BlockState state, Predicate<BlockState> cannon) {
        if (cannon.test(state) && state.hasProperty(HorizontalDirectionalBlock.FACING)) return offset(state.getValue(HorizontalDirectionalBlock.FACING), true);
        return SEAT;
    }
    /** A cannon's crew stands with their feet on the floor of the cell behind the breech; anything else holds its sitter at the centre. */
    static Vec3 offset(Direction facing, boolean cannon) {
        return cannon ? new Vec3(.5 - facing.getStepX(), 0, .5 - facing.getStepZ()) : SEAT;
    }
    /** The cell a cannon at {@code cell} facing {@code facing} is manned from. */
    public static BlockPos crewCell(BlockPos cell, Direction facing) { return cell.relative(facing.getOpposite()); }
    /** Whether the cannon at {@code cell} cannot be manned because its crew cell or the cell above holds a block; false without a horizontal facing. */
    public static boolean blocked(Ship ship, BlockPos cell) {
        return ship.state(cell).getOptionalValue(HorizontalDirectionalBlock.FACING).map(facing -> blocked(ship, cell, facing)).orElse(false);
    }
    static boolean blocked(Ship ship, BlockPos cell, Direction facing) {
        BlockPos crew = crewCell(cell, facing);
        return !ship.state(crew).isAir() || !ship.state(crew.above()).isAir();
    }
    /** Whether {@code player} mans a cannon aboard {@code ship} whose crew cell has since been filled, so they must stand down. */
    public static boolean crowdedOut(Ship ship, UUID player) { return crowdedOut(ship, player, CANNON); }
    static boolean crowdedOut(Ship ship, UUID player, Predicate<BlockState> cannon) {
        BlockPos cell = manned(ship, player, cannon);
        return cell != null && blocked(ship, cell);
    }
    /** The cannon cell {@code player} mans aboard {@code ship}, or null when they man none. */
    public static BlockPos manned(Ship ship, UUID player) { return manned(ship, player, CANNON); }
    static BlockPos manned(Ship ship, UUID player, Predicate<BlockState> cannon) {
        BlockPos cell = ship.seated.get(player);
        return cell != null && cannon.test(ship.state(cell)) ? cell : null;
    }
}
