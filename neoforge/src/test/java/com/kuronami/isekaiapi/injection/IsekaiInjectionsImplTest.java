package com.kuronami.isekaiapi.injection;

import com.google.gson.JsonParser;
import com.kuronami.isekaiapi.api.injection.LoadPredicate;
import com.kuronami.isekaiapi.api.injection.WorldgenInjection;
import com.kuronami.isekaiapi.impl.injection.IsekaiInjectionsImpl;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Declaration store lifecycle: Java registrations survive a server stop
 * (datapack clear) into the next world of the same JVM, datapack
 * declarations do not, and raw pending JSON decodes against a live
 * registry access.
 */
class IsekaiInjectionsImplTest {

    @BeforeAll
    static void boot() {
        Bootstrap.bootStrap();
    }

    private static WorldgenInjection.ForceBiomePlacement force() {
        return new WorldgenInjection.ForceBiomePlacement(
                List.of(Level.OVERWORLD), 0, LoadPredicate.ALWAYS,
                net.minecraft.resources.ResourceKey.create(
                        net.minecraft.core.registries.Registries.BIOME,
                        ResourceLocation.parse("minecraft:jungle")),
                new com.kuronami.isekaiapi.api.biomesource.BiomeZone.Always());
    }

    @Test
    void javaDeclarationsSurviveDatapackClearAcrossTwoWorlds() {
        var impl = new IsekaiInjectionsImpl();
        var javaId = ResourceLocation.parse("testns:java_decl");
        var jsonId = ResourceLocation.parse("testns:json_decl");
        impl.register(javaId, force());
        impl.registerFromJson(jsonId, force());

        // First server stop: only the datapack door clears.
        impl.clearDatapackDeclarations();
        assertTrue(impl.get(javaId).isPresent(), "Java declaration must survive into world 2");
        assertTrue(impl.get(jsonId).isEmpty(), "datapack declaration is re-read next start");
        assertEquals(1, impl.all().size());

        // Second world reloads its datapacks, then stops again: same rule.
        impl.registerFromJson(jsonId, force());
        impl.clearDatapackDeclarations();
        assertTrue(impl.get(javaId).isPresent());
        assertTrue(impl.get(jsonId).isEmpty());

        // Only an explicit unregister removes a Java registration.
        assertTrue(impl.unregister(javaId));
        assertTrue(impl.get(javaId).isEmpty());
        assertFalse(impl.unregister(javaId));
    }

    @Test
    void javaRegistrationTakesOwnershipOfJsonId() {
        var impl = new IsekaiInjectionsImpl();
        var id = ResourceLocation.parse("testns:shared");
        impl.registerFromJson(id, force());
        impl.register(id, force());
        impl.clearDatapackDeclarations();
        assertTrue(impl.get(id).isPresent(),
                "an id taken over by Java must not be dropped by the datapack clear");
    }

    @Test
    void pendingJsonDecodesAgainstLiveRegistries() {
        var impl = new IsekaiInjectionsImpl();
        var id = ResourceLocation.parse("testns:pending_wrap");
        impl.putPendingJson(id, JsonParser.parseString(
                "{\"type\":\"isekai_api:wrap_noise_router\",\"dimensions\":[\"minecraft:overworld\"],"
                        + "\"target\":\"final_density\",\"operation\":\"add\","
                        + "\"function\":{\"type\":\"minecraft:noise\",\"noise\":\"minecraft:ridge\","
                        + "\"xz_scale\":1.0,\"y_scale\":1.0}}"));
        RegistryAccess access = WorldgenInjectionCodecTest.accessWithDensityAndNoise();
        var failed = impl.decodePending(access, false);
        assertTrue(failed.isEmpty(), "registry-name function must decode: " + failed);
        assertTrue(impl.get(id).isPresent());
        assertTrue(impl.pendingJson().isEmpty());
    }
}
