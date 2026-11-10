package dev.skydock.client;

import dev.skydock.block.SkydockParticles;
import dev.skydock.gun.GunNetwork;
import dev.skydock.ship.Ship;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Sparks where an aether shot lands: aether sparks and violet dust on a hull, smoke and dust on terrain, dust on a creature. */
public final class ShotImpacts {
    static final int BURST = 8;
    private static final DustParticleOptions VIOLET = new DustParticleOptions(new Vector3f(.62f, .36f, 1f), 1f);
    private ShotImpacts() {}

    /** Spends the shared particle budget on one impact; a hull hit on a ship this client does not hold is dropped. */
    public static void receive(GunNetwork.Impact impact) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 at = impact.point();
        if (impact.ship() != null) {
            Ship ship = SkydockClient.SHIPS.get(impact.ship());
            if (ship == null || !ship.dimension.equals(mc.level.dimension())) return;
            at = ship.blockToWorld(impact.point());
        }
        double distance = mc.gameRenderer.getMainCamera().getPosition().distanceTo(at);
        int n = ParticleBudget.burst(SkydockClient.clientTick(), BURST, distance, mc.options.particles().get(), mc.isPaused());
        RandomSource random = mc.level.random;
        for (int i = 0; i < n; i++) {
            ParticleOptions type = switch (impact.kind()) {
                case GunNetwork.HULL -> i % 2 == 0 ? SkydockParticles.AETHER_SPARK.get() : VIOLET;
                case GunNetwork.TERRAIN -> i % 2 == 0 ? ParticleTypes.SMOKE : VIOLET;
                default -> VIOLET;
            };
            double vx = (random.nextDouble() - .5) * .2, vy = random.nextDouble() * .15, vz = (random.nextDouble() - .5) * .2;
            mc.particleEngine.createParticle(type, at.x, at.y, at.z, vx, vy, vz);
        }
    }
}
