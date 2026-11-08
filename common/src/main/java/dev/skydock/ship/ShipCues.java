package dev.skydock.ship;

import dev.skydock.block.SkydockSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** Sounds the server plays for ship controls. */
public final class ShipCues {
    private ShipCues() {}
    /** The telegraph's bell, heard within 24 blocks (volume 1.5 widens the server's 16-block range, and the sound fades out at 24). */
    public static void telegraphBell(ServerLevel world, Vec3 at) {
        world.playSound(null, at.x, at.y, at.z, SkydockSounds.ENGINE_TELEGRAPH_BELL.get(), SoundSource.BLOCKS, 1.5f, 1);
    }
    /** The crack of a bursting envelope, heard within 16 blocks. */
    public static void envelopePop(ServerLevel world, Vec3 at) {
        world.playSound(null, at.x, at.y, at.z, SkydockSounds.ENVELOPE_POP.get(), SoundSource.BLOCKS, 1, 1);
    }
}
