package dev.skydock.ship;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** Sounds the server plays for ship controls. */
public final class ShipCues {
    private ShipCues() {}
    /** The telegraph's bell, heard within 16 blocks. */
    public static void telegraphBell(ServerLevel world, Vec3 at) {
        world.playSound(null, at.x, at.y, at.z, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 1, 1.5f);
    }
    /** The crack of a bursting envelope, heard within 16 blocks. */
    public static void envelopePop(ServerLevel world, Vec3 at) {
        world.playSound(null, at.x, at.y, at.z, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.BLOCKS, 1, 1.4f);
    }
}
