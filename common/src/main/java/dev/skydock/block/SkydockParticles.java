package dev.skydock.block;

import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import dev.skydock.Skydock;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;

/** The particle types behind the engine smoke, steam and aether sparks; their sprites live under textures/particle. */
public final class SkydockParticles {
    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Skydock.ID, Registries.PARTICLE_TYPE);
    // SimpleParticleType's constructor is protected, so each type is an anonymous subclass.
    public static final RegistrySupplier<SimpleParticleType> STEAM_PUFF = register("steam_puff", () -> new SimpleParticleType(false) {});
    public static final RegistrySupplier<SimpleParticleType> SOOT_PUFF = register("soot_puff", () -> new SimpleParticleType(false) {});
    public static final RegistrySupplier<SimpleParticleType> AETHER_SPARK = register("aether_spark", () -> new SimpleParticleType(false) {});
    private SkydockParticles() {}
    private static RegistrySupplier<SimpleParticleType> register(String id, java.util.function.Supplier<SimpleParticleType> type) {
        return PARTICLES.register(id, type::get);
    }
    public static void init() { PARTICLES.register(); }
}
