package dev.skydock.client;

import dev.architectury.registry.registries.RegistrySupplier;
import dev.skydock.block.SkydockParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import java.util.function.Function;

/** Client providers for Skydock's three particles: an eight-frame sprite advanced by age, untinted. */
public final class SkydockParticleProviders {
    private SkydockParticleProviders() {}

    /** The look of one particle type; the numbers are tuning. */
    record Spec(int minLife, int maxLife, float rise, float drag, float size0, float size1, float alpha0, float alpha1, boolean fullBright) {}

    static final Spec STEAM = new Spec(30, 40, 0.04f, 0.96f, 0.25f, 0.6f, 0.8f, 0f, false);
    static final Spec SOOT = new Spec(40, 60, 0.03f, 0.98f, 0.3f, 0.8f, 0.9f, 0f, false);
    static final Spec SPARK = new Spec(12, 20, 0f, 0.9f, 0.12f, 0.04f, 1f, 0f, true);

    /** Hands one particle type's provider, built from the type's sprite set, to the particle engine. */
    public interface Registrar {
        void register(RegistrySupplier<SimpleParticleType> type, Function<SpriteSet, ParticleProvider<SimpleParticleType>> provider);
    }

    /**
     * Registers the three providers. The platform calls this from its own provider event (NeoForge: RegisterParticleProvidersEvent),
     * because Architectury 13.0.11's {@code ParticleProviderRegistry.register(ParticleType, ...)} is an empty method on NeoForge: its
     * platform hook is not wired, so providers given to it never reach the particle engine and the particles never appear.
     */
    public static void register(Registrar registrar) {
        registrar.register(SkydockParticles.STEAM_PUFF, sprites -> new Provider(sprites, STEAM));
        registrar.register(SkydockParticles.SOOT_PUFF, sprites -> new Provider(sprites, SOOT));
        registrar.register(SkydockParticles.AETHER_SPARK, sprites -> new Provider(sprites, SPARK));
    }

    record Provider(SpriteSet sprites, Spec spec) implements ParticleProvider<SimpleParticleType> {
        @Override public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            return new Puff(level, x, y, z, dx, dy, dz, sprites, spec);
        }
    }

    static final class Puff extends TextureSheetParticle {
        private final SpriteSet sprites;
        private final Spec spec;

        Puff(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites, Spec spec) {
            super(level, x, y, z);
            this.sprites = sprites;
            this.spec = spec;
            this.lifetime = spec.minLife + random.nextInt(spec.maxLife - spec.minLife + 1);
            this.xd = dx; this.yd = dy + spec.rise; this.zd = dz;
            this.friction = spec.drag;
            this.gravity = 0;
            this.alpha = spec.alpha0;
            setSpriteFromAge(sprites);
        }

        @Override public void tick() {
            super.tick();
            if (removed) return;
            setSpriteFromAge(sprites);
            alpha = Mth.lerp((float) age / lifetime, spec.alpha0, spec.alpha1);
        }

        @Override public float getQuadSize(float partialTick) {
            return Mth.lerp(Mth.clamp((age + partialTick) / lifetime, 0f, 1f), spec.size0, spec.size1);
        }

        @Override protected int getLightColor(float partialTick) {
            return spec.fullBright ? LightTexture.FULL_BRIGHT : super.getLightColor(partialTick);
        }

        @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
    }
}
