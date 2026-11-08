package dev.skydock.client;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The particle providers reach the platform's provider event, one per type, each with its own look. */
class SkydockParticleProvidersTest {
    @Test void eachParticleTypeIsHandedItsOwnProvider() {
        Map<String, SkydockParticleProviders.Spec> registered = new LinkedHashMap<>();
        SkydockParticleProviders.register((type, provider) -> {
            var built = provider.apply(null);
            assertTrue(built instanceof SkydockParticleProviders.Provider, type.getId() + " gets a Skydock provider");
            registered.put(type.getId().toString(), ((SkydockParticleProviders.Provider) built).spec());
        });
        assertEquals(Map.of("skydock:steam_puff", SkydockParticleProviders.STEAM, "skydock:soot_puff", SkydockParticleProviders.SOOT,
                "skydock:aether_spark", SkydockParticleProviders.SPARK), registered);
    }

    /** Architectury 13.0.11's ParticleProviderRegistry does nothing on NeoForge, so a provider given to it is never used. */
    @Test void noProviderGoesThroughArchitecturysParticleRegistry() throws IOException {
        List<Path> users;
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            users = files.filter(p -> p.toString().endsWith(".java")).filter(p -> {
                try { return Files.readString(p).contains("dev.architectury.registry.client.particle"); } catch (IOException e) { throw new RuntimeException(e); }
            }).toList();
        }
        assertEquals(List.of(), users);
    }
}
