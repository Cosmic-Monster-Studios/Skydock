package dev.skydock.ship;

import dev.skydock.block.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** When a parked ship may stop ticking and release its chunks. */
public final class ShipSleep {
    /** Consecutive restful ticks (30 s) before a ship goes dormant. */
    public static final long SLEEP_AFTER = 600;
    static final int PARK_AFTER = 200;
    static final int YARD_RELEASE_INTERVAL = 8;
    static final double PARK_RANGE = 16, APPROACH_RANGE = 12;
    /** Matches ShipNetwork's untrack range, so no client is tracking a ship when it sleeps. */
    public static final double WAKE_RANGE = 288;
    /** A ship with no player aboard or within this many blocks of its hull is unattended. */
    public static final double ATTEND_RANGE = 64;
    /** Consecutive unattended ticks (30 s) before cruise disengages. */
    public static final long CRUISE_LAPSE = 600;
    /** Ticks after a wake before a summon may take the ship, so the entities under it have a chance to load. */
    public static final long WAKE_SETTLE = 20;
    /** Squared speed in blocks/tick: the 0.001 blocks/tick speed limit squared. */
    private static final double STILL = 1e-6;
    private ShipSleep() {}

    /** Keep a buffer between parking and preloading so walking along a dock cannot churn tickets. */
    static int nextYardIdle(int ticks, boolean moored, boolean restful, boolean nearby) {
        return moored && restful && !nearby ? Math.min(PARK_AFTER, ticks + 20) : 0;
    }

    /** Only known passive building blocks and storage. Keep machinery, cargo and unknown blocks ticking. */
    static boolean passive(BlockState state) {
        if (state.isAir()) return true;
        if (state.isRandomlyTicking() || !state.getFluidState().isEmpty()) return false;
        Class<?> type = state.getBlock().getClass();
        return type == Block.class || type == RotatedPillarBlock.class || type == StairBlock.class
                || type == SlabBlock.class || type == FenceBlock.class || type == LadderBlock.class
                || type == TrapDoorBlock.class || type == IronBarsBlock.class || type == TransparentBlock.class
                || type == EngineBlock.class || type == DeviceBlock.class || type == LiftCellBlock.class
                || type == DecorationBlock.class || type == DirectionalDecorationBlock.class
                || state.is(Blocks.CHEST) || state.is(Blocks.BARREL);
    }

    static boolean idleYard(ServerLevel yard, Ship ship) {
        for (var entry : ship.blocks.entrySet()) {
            BlockState state = entry.getValue();
            if (passive(state)) continue;
            if (!state.is(Blocks.FURNACE) && !state.is(Blocks.SMOKER) && !state.is(Blocks.BLAST_FURNACE)) return false;
            BlockPos at = ship.yard.offset(entry.getKey());
            if (state.getValue(AbstractFurnaceBlock.LIT)
                    || !(yard.getBlockEntity(at) instanceof AbstractFurnaceBlockEntity furnace)
                    || !furnace.getItem(0).isEmpty()) return false;
        }
        return yard.getEntities((Entity) null, ShipManager.yardBox(ship)).isEmpty();
    }

    /** Crewed means a pilot, seated crew, or a boarding player. A ship rests when nothing moves it and it will not sink: moored, buoyant, or already lying on terrain. */
    public static boolean restful(boolean crewed, boolean cruise, boolean driven, double speedSq, boolean moored, double lift, double mass, boolean grounded) {
        return !crewed && !cruise && !driven && speedSq < STILL && (moored || lift >= mass || grounded);
    }
    /** The unattended count after one once-a-second check: any player aboard or within {@link #ATTEND_RANGE} resets it. */
    public static long nextUnattended(boolean attended, long unattendedTicks) { return attended ? 0 : unattendedTicks + 20; }
    /**
     * Cruise disengages, leaving the ship to coast to a stop, when its pilot or a crew member riding it (seated or on deck) left the game
     * with no other crew aboard, or after {@link #CRUISE_LAPSE} unattended ticks.
     */
    public static boolean cruiseLapses(boolean riderLeft, boolean crewAboard, long unattendedTicks) { return riderLeft && !crewAboard || unattendedTicks >= CRUISE_LAPSE; }
    /** Applies {@link #cruiseLapses} to a ship whose cruise is on or whose telegraph is set: both return to rest. True when it lapsed. */
    public static boolean lapseDrive(Ship ship, boolean riderLeft, boolean crewAboard, long unattendedTicks) {
        if (!(ship.cruise || ship.telegraph != Telegraph.STOP) || !cruiseLapses(riderLeft, crewAboard, unattendedTicks)) return false;
        ship.cruise = false; ship.telegraph = Telegraph.STOP; return true;
    }
    /**
     * A ship woken at {@code wokeAt} is still stirring at {@code now}, and a summon must wait, until {@link #WAKE_SETTLE} ticks have
     * passed and every chunk under the hull has its entities loaded; otherwise whoever is aboard would be left behind.
     */
    public static boolean stirring(long now, long wokeAt, boolean entitiesLoaded) { return !entitiesLoaded || wokeAt > now - WAKE_SETTLE; }
    /** The idle count after one once-a-second check: only restful time with nobody near counts, so it must be unbroken for {@link #SLEEP_AFTER}. */
    public static long nextIdle(boolean restful, boolean playerNear, long idleTicks) { return restful && !playerNear ? idleTicks + 20 : 0; }
    public static boolean sleeps(boolean restful, boolean playerNear, long idleTicks) { return restful && !playerNear && idleTicks >= SLEEP_AFTER; }
}
