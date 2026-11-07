package dev.skydock.ship;

import net.minecraft.core.Direction;

/** What a nozzle does for the ship, from the way it blows in the ship's frame (forward is -z). */
public enum NozzleJob {
    MAIN, REVERSE, SIDE, LIFT, TRIM;

    public static NozzleJob of(Direction blows) {
        return switch (blows) {
            case SOUTH -> MAIN;
            case NORTH -> REVERSE;
            case EAST, WEST -> SIDE;
            case DOWN -> LIFT;
            case UP -> TRIM;
        };
    }
}
