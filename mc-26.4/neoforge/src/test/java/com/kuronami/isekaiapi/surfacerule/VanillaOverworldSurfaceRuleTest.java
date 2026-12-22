package com.kuronami.isekaiapi.surfacerule;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The {@code isekai_api:vanilla_overworld_surface} delegate: it builds (the full vanilla
 * overworld tree reconstructs from runtime factories without error) and round-trips through
 * both its own {@code KeyDispatchDataCodec} and the dispatching
 * {@link net.minecraft.world.level.levelgen.material.rule.MaterialRule#CODEC} once the mod's codec is registered.
 */
class VanillaOverworldSurfaceRuleTest {

    @BeforeAll
    static void boot() {
        Bootstrap.bootStrap();
    }

    @Test
    void treeBuildsFromRuntimeFactories() {
        // Reconstruction touches only net.minecraft.world.level.levelgen.* (runtime), never the
        // datagen SurfaceRuleData — building it must not throw or NoClassDefFound. 26.2 biome
        // conditions resolve holders eagerly, so build against a vanilla lookup (no server here).
        var lookup = net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        var biomes = lookup.lookupOrThrow(net.minecraft.core.registries.Registries.BIOME);
        var functions = lookup.lookupOrThrow(net.minecraft.core.registries.Registries.DENSITY_FUNCTION);
        assertNotNull(VanillaOverworldSurface.buildTree(biomes, functions));
        assertNotNull(VanillaNetherSurface.buildTree(biomes));
    }

    @Test
    void unitCodecRoundTrip() {
        var codec = VanillaOverworldSurfaceRule.CODEC.codec();
        JsonElement enc = codec.encodeStart(JsonOps.INSTANCE, VanillaOverworldSurfaceRule.INSTANCE)
                .getOrThrow(msg -> new AssertionError("encode: " + msg));
        VanillaOverworldSurfaceRule dec = codec.parse(JsonOps.INSTANCE, enc)
                .getOrThrow(msg -> new AssertionError("decode: " + msg));
        assertEquals(VanillaOverworldSurfaceRule.INSTANCE, dec);
        assertTrue(dec.includeDefaultStone());
    }

    @Test
    void includeDefaultStoneFalseDecodesAndDefaultsToTrue() {
        var codec = VanillaOverworldSurfaceRule.CODEC.codec();
        VanillaOverworldSurfaceRule withoutStone = codec
                .parse(JsonOps.INSTANCE, JsonParser.parseString("{\"include_default_stone\":false}"))
                .getOrThrow(msg -> new AssertionError("decode: " + msg));
        assertFalse(withoutStone.includeDefaultStone());

        VanillaOverworldSurfaceRule defaulted = codec
                .parse(JsonOps.INSTANCE, JsonParser.parseString("{}"))
                .getOrThrow(msg -> new AssertionError("decode: " + msg));
        assertTrue(defaulted.includeDefaultStone());
    }

    @Test
    void dispatchesFromRuleSourceCodec() {
        // The registry-backed MATERIAL_RULE dispatch resolves isekai_api:vanilla_overworld_surface
        // (the mod is registered by the unitTest harness).
        JsonElement json = JsonParser.parseString("{\"type\":\"isekai_api:vanilla_overworld_surface\"}");
        MaterialRule decoded = MaterialRule.CODEC
                .parse(JsonOps.INSTANCE, json)
                .getOrThrow(msg -> new AssertionError("dispatch decode: " + msg));
        assertTrue(decoded instanceof VanillaOverworldSurfaceRule,
                "expected the delegate singleton, got " + decoded.getClass());
    }
}
