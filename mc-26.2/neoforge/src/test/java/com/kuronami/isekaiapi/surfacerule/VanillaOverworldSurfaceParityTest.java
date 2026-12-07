package com.kuronami.isekaiapi.surfacerule;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.data.worldgen.SurfaceRuleData;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Cross-checks {@link VanillaOverworldSurface} against the vanilla overworld rule assembly.
 *
 * <p>Both trees are encoded through {@link SurfaceRules.RuleSource#CODEC} and reduced to the
 * references that decide which terrain they touch: biome ids ({@code biome_is}), noise ids
 * ({@code noise}) and block states ({@code result_state}). Equality means the copy reaches every
 * biome, noise and block vanilla reaches. A dropped section (for example the Sulfur Caves
 * branches) shows up as a missing reference.
 */
class VanillaOverworldSurfaceParityTest {

    @BeforeAll
    static void boot() {
        Bootstrap.bootStrap();
    }

    @Test
    void matchesVanillaOverworldSurfaceRule() {
        var lookup = net.minecraft.data.registries.VanillaRegistries.createLookup();
        var biomes = lookup.lookupOrThrow(net.minecraft.core.registries.Registries.BIOME);
        var ops = lookup.createSerializationContext(JsonOps.INSTANCE);

        JsonElement vanilla = SurfaceRules.RuleSource.CODEC
                .encodeStart(ops, SurfaceRuleData.overworld(biomes))
                .getOrThrow(msg -> new AssertionError("vanilla encode: " + msg));
        JsonElement isekai = SurfaceRules.RuleSource.CODEC
                .encodeStart(ops, VanillaOverworldSurface.buildTree(biomes))
                .getOrThrow(msg -> new AssertionError("isekai encode: " + msg));

        assertEquals(references(vanilla), references(isekai),
                "isekai_api:vanilla_overworld_surface diverges from the vanilla overworld surface");
    }

    private static Set<String> references(JsonElement element) {
        Set<String> out = new TreeSet<>();
        collect(element, out);
        return out;
    }

    private static void collect(JsonElement element, Set<String> out) {
        if (element.isJsonArray()) {
            element.getAsJsonArray().forEach(child -> collect(child, out));
            return;
        }
        if (!element.isJsonObject()) {
            return;
        }
        JsonObject object = element.getAsJsonObject();
        for (var entry : object.entrySet()) {
            String key = entry.getKey();
            JsonElement value = entry.getValue();
            switch (key) {
                case "biome_is" -> addAll(value, "biome", out);
                case "noise" -> addAll(value, "noise", out);
                case "result_state" -> {
                    if (value.isJsonObject() && value.getAsJsonObject().has("Name")) {
                        out.add("block:" + value.getAsJsonObject().get("Name").getAsString());
                    } else if (value.isJsonPrimitive()) {
                        out.add("block:" + value.getAsString());
                    }
                }
                default -> { }
            }
            collect(value, out);
        }
    }

    private static void addAll(JsonElement value, String kind, Set<String> out) {
        if (value.isJsonArray()) {
            value.getAsJsonArray().forEach(child -> out.add(kind + ":" + child.getAsString()));
        } else {
            out.add(kind + ":" + value.getAsString());
        }
    }
}
