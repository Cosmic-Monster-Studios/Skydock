package dev.skydock.client;

import dev.skydock.block.SkydockSounds;
import dev.skydock.ship.Ship;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import java.util.UUID;

/** The wind heard aboard a ship: at the listener, rising with the ship's speed, gone once the player leaves the ship. */
final class WindSoundInstance extends AbstractTickableSoundInstance {
    private final UUID ship;

    WindSoundInstance(UUID ship) {
        super(SkydockSounds.WIND_LOOP.get(), SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
        this.ship = ship;
        looping = true; delay = 0; relative = true; attenuation = SoundInstance.Attenuation.NONE;
        x = 0; y = 0; z = 0; volume = 0;
    }

    @Override public boolean canStartSilent() { return true; }

    @Override public void tick() {
        Minecraft mc = Minecraft.getInstance();
        Ship s = SkydockClient.SHIPS.get(ship);
        if (s == null || mc.player == null || mc.level == null || !s.dimension.equals(mc.level.dimension()) || !ShipTilt.aboard(mc.player, s)) { stop(); return; }
        double speed = s.velocity.length() * 20;
        volume = (float) EffectMath.windVolume(speed);
        pitch = (float) EffectMath.windPitch(speed);
    }
}
