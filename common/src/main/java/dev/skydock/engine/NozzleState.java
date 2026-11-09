package dev.skydock.engine;

import dev.skydock.ship.NozzleJob;
import net.minecraft.core.BlockPos;

import java.util.function.Predicate;

/**
 * The unblocked jets of one or more duct networks, by job: summed aft and fore capacity, off-centre side jets (which turn), all side
 * jets (which slide), lift jets and trim jets. {@link #NONE} for a ship with no networks, which flies on its old engines as today.
 */
public record NozzleState(double mainCapacity, double reverseCapacity, int turnSide, int slideSide, int lift, int trim) {
    public static final NozzleState NONE = new NozzleState(0, 0, 0, 0, 0, 0);

    /** The unblocked jets of one network. */
    public static NozzleState of(DriveNetworks.Network n) {
        return new NozzleState(n.capacity(NozzleJob.MAIN), n.capacity(NozzleJob.REVERSE), n.count(NozzleJob.SIDE, true),
                n.count(NozzleJob.SIDE, false), n.count(NozzleJob.LIFT, false), n.count(NozzleJob.TRIM, false));
    }

    /** Every network's jets: what the ship can use once its engines burn. */
    public static NozzleState fitted(DriveNetworks nets) {
        NozzleState sum = NONE;
        for (DriveNetworks.Network n : nets.networks()) sum = sum.plus(of(n));
        return sum;
    }

    /** The jets of the networks holding at least one engine that {@code burned} this tick. */
    public static NozzleState live(DriveNetworks nets, Predicate<BlockPos> burned) {
        NozzleState sum = NONE;
        for (DriveNetworks.Network n : nets.networks()) if (n.engines().stream().anyMatch(burned)) sum = sum.plus(of(n));
        return sum;
    }

    public NozzleState plus(NozzleState o) {
        return new NozzleState(mainCapacity + o.mainCapacity, reverseCapacity + o.reverseCapacity, turnSide + o.turnSide,
                slideSide + o.slideSide, lift + o.lift, trim + o.trim);
    }
}
