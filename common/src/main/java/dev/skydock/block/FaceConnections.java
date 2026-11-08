package dev.skydock.block;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;

/** Rotates and mirrors the horizontal connections of a six-way connected block, indexed N, E, S, W. Up and down never change. Pure so it can be tested without a registered block. */
public final class FaceConnections {
    private FaceConnections() {}

    /** The horizontal faces in index order. */
    public static final Direction[] HORIZONTAL = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    /** Moves each horizontal connection to the side it faces after the rotation. */
    public static boolean[] rotate(boolean[] nesw, Rotation rotation) {
        boolean[] out = new boolean[4];
        for (int i = 0; i < 4; i++) out[index(rotation.rotate(HORIZONTAL[i]))] = nesw[i];
        return out;
    }

    /** Moves each horizontal connection to the side it faces after the mirror. */
    public static boolean[] mirror(boolean[] nesw, Mirror mirror) {
        boolean[] out = new boolean[4];
        for (int i = 0; i < 4; i++) out[index(mirror.mirror(HORIZONTAL[i]))] = nesw[i];
        return out;
    }

    private static int index(Direction direction) {
        return switch (direction) {
            case NORTH -> 0; case EAST -> 1; case SOUTH -> 2; case WEST -> 3;
            default -> throw new IllegalArgumentException("Not a horizontal face: " + direction);
        };
    }
}
