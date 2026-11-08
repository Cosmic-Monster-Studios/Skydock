package dev.skydock.client;

import dev.skydock.block.EngineKind;
import dev.skydock.ship.DriveTelemetry;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import dev.skydock.ship.Telegraph;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * What a part renderer draws from. {@code ship} is null in the world. {@code airflow} is the ship's velocity in the north frame
 * (blocks/tick), {@code speed} its horizontal speed (blocks/second), {@code night} 0..1, {@code light} packed, {@code distance} to the camera.
 */
public record PartContext(Ship ship, BlockPos cell, BlockState state, float partialTick, long gameTime, float timePartial, int telegraph, double output,
                          boolean powered, boolean fuelled, EngineKind bestKind, Vec3 airflow, double speed, float night, int light, double distance) {
    /** A part in the world: as on a parked ship, at STOP with nothing burning. */
    public static PartContext idle(BlockPos cell, BlockState state, long gameTime, float timePartial, float night, int light, double distance) {
        return new PartContext(null, cell, state, 0, gameTime, timePartial, Telegraph.STOP, 0, false, false, null, Vec3.ZERO, 0, night, light, distance);
    }
    /**
     * A formed engine's controller in the world: never powered, {@code burning} (its {@code LIT}) as fuelled so it idles, at
     * {@code output}, of {@code kind}.
     */
    public static PartContext world(BlockPos cell, BlockState state, long gameTime, float timePartial, float night, int light, double distance,
                                    double output, boolean burning, EngineKind kind) {
        return new PartContext(null, cell, state, 0, gameTime, timePartial, Telegraph.STOP, output, false, burning, kind, Vec3.ZERO, 0, night, light, distance);
    }
    /** A part aboard {@code ship}, reading its drive. */
    public static PartContext aboard(Ship ship, BlockPos cell, BlockState state, float partialTick, long gameTime, float timePartial, float night, int light, double distance) {
        return new PartContext(ship, cell, state, partialTick, gameTime, timePartial, ship.telegraph, ship.output, ship.powered, DriveTelemetry.fuelled(ship.endurance),
                ship.bestKind, ShipPose.rotate(ship.velocity, -ship.pose.yaw()), ship.velocity.horizontalDistance() * 20, night, light, distance);
    }
    /** Game time in ticks, with the frame's fraction of a tick. */
    public double time() { return gameTime + timePartial; }
}
