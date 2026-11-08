package dev.skydock.client;

import dev.skydock.ship.Ship;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * One layer of one engine's sound, looping at the engine's cell. It follows the engine's output while the engine is heard and its ship
 * is powered; after {@link #end()}, or once the ship stops burning, it fades from its last volume over {@link EffectMath#FADE_TICKS}.
 */
final class EngineSoundInstance extends AbstractTickableSoundInstance {
    private final HeardEngine engine;
    private final String layer;
    private boolean ended;
    /** Ticks since the fade began, or -1 while following the engine. */
    private int fade = -1;
    private float lastVolume;

    EngineSoundInstance(HeardEngine engine, String layer, SoundEvent event) {
        super(event, SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
        this.engine = engine; this.layer = layer;
        looping = true; delay = 0;
        Ship ship = SkydockClient.SHIPS.get(engine.ship());
        if (ship != null) { place(ship); follow(ship); }
    }

    /** Starts the fade: the engine is no longer among the heard. */
    void end() {
        if (ended) return;
        ended = true;
        if (fade < 0) fade = 0;
    }
    /** Cancels a fade, so the loop follows its engine again. */
    void resume() { ended = false; fade = -1; }

    @Override public boolean canStartSilent() { return true; }

    @Override public void tick() {
        Ship ship = SkydockClient.SHIPS.get(engine.ship());
        var level = Minecraft.getInstance().level;
        // A pruned ship, another dimension's ship or a hull update that removed the engine silences the loop at once.
        if (ship == null || level == null || !ship.dimension.equals(level.dimension()) || !ShipEffects.hasEngine(ship, engine.cell())) { stop(); return; }
        place(ship);
        if (!ended && ship.powered) { fade = -1; follow(ship); return; }
        if (fade < 0) fade = 0;
        volume = lastVolume * (float) EffectMath.loopFade(++fade);
        if (volume <= 0) stop();
    }

    private void place(Ship ship) {
        Vec3 at = ship.blockToWorld(Vec3.atCenterOf(engine.cell()));
        x = at.x; y = at.y; z = at.z;
    }
    private void follow(Ship ship) {
        volume = lastVolume = (float) EffectMath.engineVolume(ship.output);
        pitch = (float) EffectMath.layerPitch(layer, ship.output);
    }
}
