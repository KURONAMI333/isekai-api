package com.kuronami.isekaiapi.surfacerule;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.data.worldgen.material.OverworldMaterialRules;
import net.minecraft.data.worldgen.material.VanillaMaterialConditions;
import net.minecraft.data.worldgen.material.VanillaMaterialRules;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Cross-checks {@link VanillaOverworldSurface} against the vanilla 26.3 overworld material-rule
 * assembly ({@link OverworldMaterialRules}).
 *
 * <p>The vanilla rule is a registry tree of references, so its JSON is expanded through the
 * material-rule registry before both trees are reduced to the references that decide which
 * terrain they touch: biome ids ({@code biome_is}), noise ids ({@code noise}) and block states
 * ({@code result_state}). Equality means the copy reaches every biome, noise and block vanilla
 * reaches. A dropped section (for example the Sulfur Caves branches) shows up as a missing
 * reference.
 */
class VanillaOverworldSurfaceParityTest {

    @BeforeAll
    static void boot() {
        Bootstrap.bootStrap();
    }

    @Test
    void matchesVanillaOverworldMaterialRules() {
        var lookup = VanillaRegistries.createWorldLookup();
        var biomes = lookup.lookupOrThrow(Registries.BIOME);
        var functions = lookup.lookupOrThrow(Registries.DENSITY_FUNCTION);

        // Re-bootstrap the material rules on top of the vanilla lookup. The vanilla lookup
        // already carries them, and RegistrySetBuilder refuses to build a registry twice, so
        // those two registries are hidden from the context and built here instead.
        var context = without(lookup, Registries.MATERIAL_RULE, Registries.MATERIAL_CONDITION);
        var rules = new RegistrySetBuilder()
                .add(Registries.MATERIAL_RULE, VanillaMaterialRules::bootstrap)
                .add(Registries.MATERIAL_CONDITION, VanillaMaterialConditions::bootstrap)
                .build(context);
        var ruleRegistry = rules.lookupOrThrow(Registries.MATERIAL_RULE);
        var ops = rules.createSerializationContext(JsonOps.INSTANCE);

        JsonElement vanilla = encode(ops, MaterialRule.CODEC, ruleRegistry.getOrThrow(OverworldMaterialRules.OVERWORLD).value(), "vanilla");
        vanilla = expand(vanilla, ops, ruleRegistry, new HashSet<>());

        JsonElement isekai = encode(ops, MaterialRule.CODEC, VanillaOverworldSurface.buildTree(biomes, functions), "isekai");

        assertEquals(references(vanilla), references(isekai),
                "isekai_api:vanilla_overworld_surface diverges from the vanilla overworld material rules");
    }

    @SafeVarargs
    private static HolderLookup.Provider without(HolderLookup.Provider base, ResourceKey<? extends net.minecraft.core.Registry<?>>... hidden) {
        Set<ResourceKey<? extends net.minecraft.core.Registry<?>>> hide = Set.of(hidden);
        return new HolderLookup.Provider() {
            @Override
            public Stream<ResourceKey<? extends net.minecraft.core.Registry<?>>> listRegistryKeys() {
                return base.listRegistryKeys().filter(key -> !hide.contains(key));
            }

            @Override
            public <T> Optional<? extends HolderLookup.RegistryLookup<T>> lookup(ResourceKey<? extends net.minecraft.core.Registry<? extends T>> key) {
                return hide.contains(key) ? Optional.empty() : base.lookup(key);
            }
        };
    }

    private static <T> JsonElement encode(com.mojang.serialization.DynamicOps<JsonElement> ops,
                                          com.mojang.serialization.Codec<T> codec, T value, String side) {
        return codec.encodeStart(ops, value)
                .getOrThrow(msg -> new AssertionError(side + " encode: " + msg));
    }

    /** Replaces {@code minecraft:<path>} rule references with the JSON of the registered rule. */
    private static JsonElement expand(JsonElement element,
                                      com.mojang.serialization.DynamicOps<JsonElement> ops,
                                      HolderGetter<MaterialRule> rules,
                                      Set<ResourceKey<MaterialRule>> path) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            String id = element.getAsString();
            if (id.indexOf(':') > 0) {
                ResourceKey<MaterialRule> key = ResourceKey.create(Registries.MATERIAL_RULE, Identifier.parse(id));
                if (!path.contains(key)) {
                    var holder = rules.get(key);
                    if (holder.isPresent()) {
                        path.add(key);
                        JsonElement encoded = encode(ops, MaterialRule.CODEC, holder.get().value(), id);
                        JsonElement expanded = expand(encoded, ops, rules, path);
                        path.remove(key);
                        return expanded;
                    }
                }
            }
            return element;
        }
        if (element.isJsonArray()) {
            JsonArray result = new JsonArray();
            element.getAsJsonArray().forEach(child -> result.add(expand(child, ops, rules, path)));
            return result;
        }
        if (element.isJsonObject()) {
            JsonObject result = new JsonObject();
            element.getAsJsonObject().entrySet()
                    .forEach(entry -> result.add(entry.getKey(), expand(entry.getValue(), ops, rules, path)));
            return result;
        }
        return element;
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
