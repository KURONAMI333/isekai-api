package com.kuronami.isekaiapi.biome;

import com.kuronami.isekaiapi.api.remap.CarvingStep;

import com.google.gson.JsonObject;
import com.kuronami.isekaiapi.api.biome.BiomeScaffoldSpec;
import com.kuronami.isekaiapi.api.biome.BiomeScaffolder;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The scaffold renderer: generated JSON must be loadable vanilla 26.2
 * biome data — full feature-table length, every mob category present — and
 * must survive a round-trip through {@link Biome#DIRECT_CODEC} with its
 * climate and generation rows intact.
 */
class BiomeScaffolderTest {

    @BeforeAll
    static void boot() {
        Bootstrap.bootStrap();
    }

    private static Biome decode(JsonObject json) {
        // RegistryOps so placed-feature / carver holders resolve against vanilla.
        var ops = net.minecraft.resources.RegistryOps.create(JsonOps.INSTANCE,
                net.minecraft.data.registries.VanillaRegistries.createWorldLookup());
        return Biome.DIRECT_CODEC.parse(ops, json)
                .getOrThrow(msg -> new AssertionError("generated biome JSON did not decode: " + msg));
    }

    /** Effective integer attribute value (entry modifier over the attribute default). */
    private static <T> T effective(Biome biome, net.minecraft.world.attribute.EnvironmentAttribute<T> attribute) {
        var entry = biome.getAttributes().get(attribute);
        var fallback = attribute.defaultValue();
        return entry == null ? fallback : entry.applyModifier(fallback);
    }

    @Test
    void overworldLikeTemplateRendersFullLengthTables() {
        JsonObject json = BiomeScaffolder.toJson(
                BiomeScaffoldSpec.overworldLike(0.8F, 0.4F, 7907327, 12638463, 4159204, 329011));

        // 11 decoration steps (incl. TOP_LAYER_MODIFICATION), all empty here.
        assertEquals(GenerationStep.Decoration.values().length, json.getAsJsonArray("features").size());
        assertEquals(11, GenerationStep.Decoration.values().length);
        for (var step : json.getAsJsonArray("features")) {
            assertEquals(0, step.getAsJsonArray().size());
        }

        // Every mob category is a key, each with an empty row list.
        JsonObject spawners = json.getAsJsonObject("attributes").getAsJsonObject("minecraft:gameplay/natural_mob_spawns").getAsJsonObject("argument").getAsJsonObject("spawns_by_category");
        for (MobCategory category : MobCategory.values()) {
            assertTrue(spawners.has(category.getSerializedName()),
                    "spawners must carry category " + category.getSerializedName());
            assertEquals(0, spawners.getAsJsonArray(category.getSerializedName()).size());
        }
        assertEquals(Set.of("monster", "creature", "ambient", "axolotls",
                        "underground_water_creature", "water_creature", "water_ambient", "misc"),
                spawners.keySet().stream().collect(java.util.stream.Collectors.toSet()));

        assertEquals(0.8F, json.get("temperature").getAsFloat(), 0.0F);
        assertEquals(0.4F, json.get("downfall").getAsFloat(), 0.0F);
        assertTrue(json.get("has_precipitation").getAsBoolean());
        assertEquals("none", json.get("temperature_modifier").getAsString());
    }

    @Test
    void emptyTemplateDecodesThroughVanillaCodec() {
        JsonObject json = BiomeScaffolder.toJson(BiomeScaffoldSpec.empty(1.2F, 0.9F));
        Biome biome = decode(json);

        assertEquals(1.2F, biome.getBaseTemperature(), 0.0F);
        assertTrue(biome.hasPrecipitation());
        assertEquals(GenerationStep.Decoration.values().length,
                biome.getGenerationSettings().features().size());
        // The empty template writes explicit "#000000" colours; 26.2 decodes RGB
        // strings opaque (alpha FF), so the effective value is opaque black, not the
        // attribute default (0 with no alpha).
        assertEquals(net.minecraft.util.ARGB.vector3fFromRGB24(0),
                effective(biome, net.minecraft.world.attribute.EnvironmentAttributes.SKY_COLOR));
        assertEquals(net.minecraft.util.ARGB.vector3fFromRGB24(0),
                effective(biome, net.minecraft.world.attribute.EnvironmentAttributes.FOG_COLOR));
    }

    @Test
    void builderRowsSurviveDecode() {
        var spec = BiomeScaffoldSpec.builder()
                .hasPrecipitation(false)
                .temperature(-0.5F)
                .temperatureModifier(Biome.TemperatureModifier.FROZEN)
                .downfall(0.2F)
                .skyColor(100)
                .fogColor(200)
                .waterColor(300)
                .waterFogColor(400)
                .grassColorOverride(500)
                .foliageColorOverride(600)
                .carver(CarvingStep.AIR, Identifier.parse("minecraft:cave"))
                .feature(GenerationStep.Decoration.UNDERGROUND_ORES,
                        Identifier.parse("minecraft:ore_iron_upper"))
                .feature(GenerationStep.Decoration.TOP_LAYER_MODIFICATION,
                        Identifier.parse("minecraft:freeze_top_layer"))
                .spawner(MobCategory.MONSTER, new BiomeScaffoldSpec.SpawnEntry(
                        Identifier.parse("minecraft:zombie"), 95, 1, 4))
                .spawnCost(Identifier.parse("minecraft:zombie"), 1.0, 0.5)
                .build();

        JsonObject json = BiomeScaffolder.toJson(spec);
        assertEquals("frozen", json.get("temperature_modifier").getAsString());
        // 26.2 colour fields are "#rrggbb" strings (STRING_RGB_COLOR), not integers.
        assertEquals(500, Integer.parseInt(
                json.getAsJsonObject("effects").get("grass_color").getAsString().substring(1), 16));
        assertEquals(600, Integer.parseInt(
                json.getAsJsonObject("effects").get("foliage_color").getAsString().substring(1), 16));
        assertEquals(List.of("minecraft:cave"),
                json.getAsJsonArray("carvers").asList()
                        .stream().map(e -> e.getAsString()).toList());

        Biome biome = decode(json);
        assertFalse(biome.hasPrecipitation());
        assertEquals(-0.5F, biome.getBaseTemperature(), 0.0F);
        // Decoded RGB colours carry an opaque alpha channel (ARGB.opaque).
        assertEquals(net.minecraft.util.ARGB.vector3fFromRGB24(100),
                effective(biome, net.minecraft.world.attribute.EnvironmentAttributes.SKY_COLOR));
        assertEquals(net.minecraft.util.ARGB.vector3fFromRGB24(200),
                effective(biome, net.minecraft.world.attribute.EnvironmentAttributes.FOG_COLOR));
        assertEquals(net.minecraft.util.ARGB.opaque(500),
                biome.getSpecialEffects().grassColorOverride().orElseThrow());
        assertEquals(net.minecraft.util.ARGB.opaque(600),
                biome.getSpecialEffects().foliageColorOverride().orElseThrow());

        var features = biome.getGenerationSettings().features();
        assertEquals(GenerationStep.Decoration.values().length, features.size());
        var oreStep = features.get(GenerationStep.Decoration.UNDERGROUND_ORES.ordinal());
        assertEquals(1, oreStep.size());
        assertEquals(Identifier.parse("minecraft:ore_iron_upper"),
                oreStep.get(0).unwrapKey().orElseThrow().identifier());
        var topStep = features.get(GenerationStep.Decoration.TOP_LAYER_MODIFICATION.ordinal());
        assertEquals(1, topStep.size());

        var carvers = biome.getGenerationSettings().getCarvers();
        assertEquals(1, java.util.stream.StreamSupport.stream(carvers.spliterator(), false).count());

        var mobSettings = biome.getAttributes().get(net.minecraft.world.attribute.EnvironmentAttributes.NATURAL_MOB_SPAWNS).applyModifier(net.minecraft.world.attribute.EnvironmentAttributes.NATURAL_MOB_SPAWNS.defaultValue());
        var zombieRows = mobSettings.getMobsInCategory(MobCategory.MONSTER);
        assertEquals(1, zombieRows.unwrap().size());
        var zombieWeighted = zombieRows.unwrap().get(0);
        var zombie = zombieWeighted.value();
        assertEquals(Identifier.parse("minecraft:zombie"),
                net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(zombie.type()));
        assertEquals(95, zombieWeighted.weight());
        assertEquals(1, zombie.count().minInclusive());
        assertEquals(4, zombie.count().maxInclusive());

        var cost = mobSettings.getMobSpawnCost(zombie.type());
        assertEquals(1.0, cost.energyBudget(), 0.0);
        assertEquals(0.5, cost.charge(), 0.0);
    }

    @Test
    void unsetStepsPadToFullLengthInsteadOfShortening() {
        // Only the last step is filled; the renderer must still emit all 11
        // arrays so the positional table lines up with vanilla's steps.
        var spec = BiomeScaffoldSpec.builder()
                .feature(GenerationStep.Decoration.TOP_LAYER_MODIFICATION,
                        Identifier.parse("minecraft:freeze_top_layer"))
                .build();
        var features = BiomeScaffolder.toJson(spec).getAsJsonArray("features");
        assertEquals(11, features.size());
        assertEquals(0, features.get(0).getAsJsonArray().size());
        assertEquals(1, features.get(10).getAsJsonArray().size());
    }

    @Test
    void spawnEntryRejectsInvertedPackRange() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new BiomeScaffoldSpec.SpawnEntry(
                        Identifier.parse("minecraft:zombie"), 10, 5, 1));
    }

    @Test
    void spawnEntryRejectsVanillaInvalidRows() {
        // Vanilla's spawner codec wants a non-negative weight and positive
        // pack counts; rows it would reject must not be constructible.
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new BiomeScaffoldSpec.SpawnEntry(
                        Identifier.parse("minecraft:zombie"), -1, 1, 4));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new BiomeScaffoldSpec.SpawnEntry(
                        Identifier.parse("minecraft:zombie"), 10, 0, 4));
    }

    @Test
    void specRejectsNonFiniteClimateAndOutOfRangeColors() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> BiomeScaffoldSpec.builder().temperature(Float.NaN).build());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> BiomeScaffoldSpec.builder().downfall(Float.POSITIVE_INFINITY).build());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> BiomeScaffoldSpec.builder().skyColor(-1).build());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> BiomeScaffoldSpec.builder().waterColor(0x1000000).build());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> BiomeScaffoldSpec.builder().grassColorOverride(0x1000000).build());
    }

    @Test
    void specRejectsMoreFeatureStepsThanDecorationHas() {
        java.util.List<java.util.List<Identifier>> tooMany = new java.util.ArrayList<>();
        for (int i = 0; i <= GenerationStep.Decoration.values().length; i++) {
            tooMany.add(List.of());
        }
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new BiomeScaffoldSpec(true, 0.8F, net.minecraft.world.level.biome.Biome.TemperatureModifier.NONE,
                        0.4F, 0, 0, 0, 0, java.util.OptionalInt.empty(), java.util.OptionalInt.empty(),
                        java.util.Map.of(), tooMany, java.util.Map.of(), java.util.Map.of()));
    }
}
