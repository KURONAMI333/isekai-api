package com.kuronami.isekaiapi.injection;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.kuronami.isekaiapi.api.biomesource.BiomeZone;
import com.kuronami.isekaiapi.api.injection.LoadPredicate;
import com.kuronami.isekaiapi.api.injection.WorldgenInjection;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * JSON codec coverage for all six {@link WorldgenInjection} variants:
 * canonical type names, defaults (priority 0, predicate always, zone always),
 * error cases, and Java-object encode/decode round-trips.
 */
class WorldgenInjectionCodecTest {

    @BeforeAll
    static void boot() {
        Bootstrap.bootStrap();
    }

    private static WorldgenInjection decode(String json) {
        JsonElement el = JsonParser.parseString(json);
        return WorldgenInjection.CODEC.parse(JsonOps.INSTANCE, el)
                .getOrThrow(true, msg -> { throw new AssertionError("decode failed: " + msg + " for " + json); });
    }

    private static String encode(WorldgenInjection injection) {
        return WorldgenInjection.CODEC.encodeStart(JsonOps.INSTANCE, injection)
                .getOrThrow(true, msg -> { throw new AssertionError("encode failed: " + msg); }).toString();
    }

    private static ResourceKey<Biome> biomeKey(String path) {
        return ResourceKey.create(Registries.BIOME, new ResourceLocation(path));
    }

    @Test
    void addSurfaceRuleDecodesWithDefaults() {
        var decoded = assertInstanceOf(WorldgenInjection.AddSurfaceRule.class, decode(
                "{\"type\":\"isekai_api:add_surface_rule\",\"dimensions\":[\"minecraft:overworld\"],"
                        + "\"placement\":\"prepend\","
                        + "\"rule\":{\"type\":\"minecraft:block\",\"result_state\":{\"Name\":\"minecraft:stone\"}}}"));
        assertEquals(Set.of(Level.OVERWORLD), Set.copyOf(decoded.dimensions()));
        assertEquals(0, decoded.priority());
        assertInstanceOf(LoadPredicate.Always.class, decoded.predicate());
        assertEquals(WorldgenInjection.AddSurfaceRule.Placement.PREPEND, decoded.placement());

        var appended = assertInstanceOf(WorldgenInjection.AddSurfaceRule.class, decode(
                "{\"type\":\"isekai_api:add_surface_rule\",\"dimensions\":[\"minecraft:the_nether\"],"
                        + "\"priority\":-3,\"placement\":\"append\","
                        + "\"predicate\":{\"type\":\"isekai_api:mod_loaded\",\"mod_id\":\"friend\"},"
                        + "\"rule\":{\"type\":\"minecraft:block\",\"result_state\":{\"Name\":\"minecraft:dirt\"}}}"));
        assertEquals(-3, appended.priority());
        assertEquals(new LoadPredicate.ModLoaded("friend"), appended.predicate());
        assertEquals(WorldgenInjection.AddSurfaceRule.Placement.APPEND, appended.placement());
    }

    @Test
    void wrapNoiseRouterDecodesEveryFieldAndOperation() {
        String[][] fields = {
                {"barrier", "BARRIER"},
                {"fluid_level_floodedness", "FLUID_LEVEL_FLOODEDNESS"},
                {"fluid_level_spread", "FLUID_LEVEL_SPREAD"},
                {"lava", "LAVA"},
                {"temperature", "TEMPERATURE"},
                {"vegetation", "VEGETATION"},
                {"continents", "CONTINENTS"},
                {"erosion", "EROSION"},
                {"depth", "DEPTH"},
                {"ridges", "RIDGES"},
                {"initial_density_without_jaggedness", "INITIAL_DENSITY_WITHOUT_JAGGEDNESS"},
                {"final_density", "FINAL_DENSITY"},
                {"vein_toggle", "VEIN_TOGGLE"},
                {"vein_ridged", "VEIN_RIDGED"},
                {"vein_gap", "VEIN_GAP"},
        };
        for (String[] field : fields) {
            var decoded = assertInstanceOf(WorldgenInjection.WrapNoiseRouter.class, decode(
                    "{\"type\":\"isekai_api:wrap_noise_router\",\"dimensions\":[\"minecraft:overworld\"],"
                            + "\"target\":\"" + field[0] + "\",\"operation\":\"add\","
                            + "\"function\":0.5}"));
            assertEquals(field[1], decoded.target().name(), field[0]);
            assertEquals(WorldgenInjection.WrapNoiseRouter.Operation.ADD, decoded.operation());
        }
        for (String op : List.of("add", "multiply", "min", "max", "replace")) {
            var decoded = assertInstanceOf(WorldgenInjection.WrapNoiseRouter.class, decode(
                    "{\"type\":\"isekai_api:wrap_noise_router\",\"dimensions\":[\"minecraft:overworld\"],"
                            + "\"target\":\"final_density\",\"operation\":\"" + op + "\","
                            + "\"function\":0.5}"));
            assertEquals(op.toUpperCase(), decoded.operation().name());
        }
    }

    @Test
    void biomeReplacementVariantsDecode() {
        var forced = assertInstanceOf(WorldgenInjection.ForceBiomePlacement.class, decode(
                "{\"type\":\"isekai_api:force_placement\",\"dimensions\":[\"minecraft:overworld\"],"
                        + "\"replacement\":\"minecraft:jungle\","
                        + "\"zone\":{\"type\":\"isekai_api:chunk_box\",\"min_chunk_x\":0,"
                        + "\"max_chunk_x\":2,\"min_chunk_z\":0,\"max_chunk_z\":2}}"));
        assertEquals(biomeKey("minecraft:jungle"), forced.replacement());
        assertInstanceOf(BiomeZone.ChunkBox.class, forced.zone());

        // Omitted zone defaults to always.
        var forcedDefault = assertInstanceOf(WorldgenInjection.ForceBiomePlacement.class, decode(
                "{\"type\":\"isekai_api:force_placement\",\"dimensions\":[\"minecraft:overworld\"],"
                        + "\"replacement\":\"minecraft:jungle\"}"));
        assertInstanceOf(BiomeZone.Always.class, forcedDefault.zone());

        var partial = assertInstanceOf(WorldgenInjection.ReplaceBiomePartially.class, decode(
                "{\"type\":\"isekai_api:replace_partially\",\"dimensions\":[\"minecraft:overworld\"],"
                        + "\"targets\":[\"minecraft:plains\",\"minecraft:desert\"],"
                        + "\"replacement\":\"minecraft:savanna\","
                        + "\"zone\":{\"type\":\"isekai_api:y_between\",\"min\":0,\"max\":64}}"));
        assertEquals(Set.of(biomeKey("minecraft:plains"), biomeKey("minecraft:desert")),
                partial.targets().keys());
        assertEquals(biomeKey("minecraft:savanna"), partial.replacement());
        assertInstanceOf(BiomeZone.YBetween.class, partial.zone());

        var fully = assertInstanceOf(WorldgenInjection.ReplaceBiomeFully.class, decode(
                "{\"type\":\"isekai_api:replace_fully\",\"dimensions\":[\"minecraft:overworld\"],"
                        + "\"targets\":{\"keys\":[\"minecraft:ocean\"],\"tags\":[\"#minecraft:is_ocean\"]},"
                        + "\"replacement\":\"minecraft:deep_ocean\"}"));
        assertEquals(Set.of(biomeKey("minecraft:ocean")), fully.targets().keys());
        assertEquals(1, fully.targets().tags().size());
        assertEquals("minecraft:is_ocean",
                fully.targets().tags().iterator().next().location().toString());
    }

    @Test
    void addBiomePointsDecodes() {
        var decoded = assertInstanceOf(WorldgenInjection.AddBiomePoints.class, decode(
                "{\"type\":\"isekai_api:add_points\",\"dimensions\":[\"minecraft:overworld\"],"
                        + "\"points\":[{\"point\":{\"temperature\":[-1.0,1.0],\"humidity\":[-1.0,1.0],"
                        + "\"continentalness\":[-1.0,1.0],\"erosion\":[-1.0,1.0],\"depth\":[0.0,0.0],"
                        + "\"weirdness\":[-1.0,1.0],\"offset\":0.0},\"biome\":\"minecraft:jungle\"}]}"));
        assertEquals(1, decoded.points().size());
        var entry = decoded.points().get(0);
        assertEquals(biomeKey("minecraft:jungle"), entry.biome());
        assertEquals(0L, entry.point().offset());
        assertEquals(-10000L, entry.point().temperature().min());
        assertEquals(10000L, entry.point().temperature().max());
    }

    @Test
    void javaObjectsRoundTripThroughJson() {
        List<WorldgenInjection> all = List.of(
                new WorldgenInjection.AddSurfaceRule(
                        List.of(Level.OVERWORLD), 3, new LoadPredicate.ModLoaded("friend"),
                        WorldgenInjection.AddSurfaceRule.Placement.APPEND,
                        SurfaceRules.state(Blocks.STONE.defaultBlockState())),
                new WorldgenInjection.WrapNoiseRouter(
                        List.of(Level.OVERWORLD), 0, LoadPredicate.ALWAYS,
                        WorldgenInjection.WrapNoiseRouter.RouterField.FINAL_DENSITY,
                        WorldgenInjection.WrapNoiseRouter.Operation.ADD,
                        DensityFunctions.constant(0.25)),
                new WorldgenInjection.ForceBiomePlacement(
                        List.of(Level.OVERWORLD), 0, LoadPredicate.ALWAYS,
                        biomeKey("minecraft:jungle"), new BiomeZone.YAbove(64)),
                new WorldgenInjection.ReplaceBiomePartially(
                        List.of(Level.OVERWORLD), 1, LoadPredicate.ALWAYS,
                        com.kuronami.isekaiapi.api.remap.BiomeSelection.ofKeys(
                                Set.of(biomeKey("minecraft:plains"))),
                        biomeKey("minecraft:savanna"), new BiomeZone.Always()),
                new WorldgenInjection.ReplaceBiomeFully(
                        List.of(Level.OVERWORLD), 0, LoadPredicate.ALWAYS,
                        com.kuronami.isekaiapi.api.remap.BiomeSelection.ofKeys(
                                Set.of(biomeKey("minecraft:ocean"))),
                        biomeKey("minecraft:deep_ocean")),
                new WorldgenInjection.AddBiomePoints(
                        List.of(Level.OVERWORLD), 0, LoadPredicate.ALWAYS,
                        List.of(new WorldgenInjection.AddBiomePoints.ClimatePointEntry(
                                new Climate.ParameterPoint(
                                        Climate.Parameter.span(-1.0f, 1.0f),
                                        Climate.Parameter.span(-1.0f, 1.0f),
                                        Climate.Parameter.span(-1.0f, 1.0f),
                                        Climate.Parameter.span(-1.0f, 1.0f),
                                        Climate.Parameter.point(0.0f),
                                        Climate.Parameter.span(-1.0f, 1.0f),
                                        0L),
                                biomeKey("minecraft:jungle")))));
        for (WorldgenInjection injection : all) {
            String json = encode(injection);
            WorldgenInjection back = decode(json);
            assertEquals(injection.getClass(), back.getClass(), json);
            assertEquals(injection.dimensions(), back.dimensions(), json);
            assertEquals(injection.priority(), back.priority(), json);
            assertEquals(injection.predicate(), back.predicate(), json);
        }
        // Full record equality holds for the biome-side variants (their
        // payloads are records with value equality).
        assertEquals(all.get(3), decode(encode(all.get(3))));
        assertEquals(all.get(4), decode(encode(all.get(4))));
        assertEquals(all.get(5), decode(encode(all.get(5))));
    }

    /**
     * A minimal registry access with the two worldgen registries a
     * {@code wrap_noise_router} function can reference. The bootstrap JVM has
     * no datapack registries, so they are built by hand here.
     */
    static net.minecraft.core.RegistryAccess accessWithDensityAndNoise() {
        var root = new net.minecraft.core.MappedRegistry<net.minecraft.core.Registry<?>>(
                ResourceKey.createRegistryKey(new ResourceLocation("minecraft", "root")),
                com.mojang.serialization.Lifecycle.experimental());
        var noises = new net.minecraft.core.MappedRegistry<
                net.minecraft.world.level.levelgen.synth.NormalNoise.NoiseParameters>(
                Registries.NOISE, com.mojang.serialization.Lifecycle.experimental());
        noises.register(ResourceKey.create(Registries.NOISE, new ResourceLocation("minecraft:ridge")),
                new net.minecraft.world.level.levelgen.synth.NormalNoise.NoiseParameters(
                        -3, List.of(1.0, 2.0, 1.0)), com.mojang.serialization.Lifecycle.stable());
        var densityFunctions = new net.minecraft.core.MappedRegistry<
                net.minecraft.world.level.levelgen.DensityFunction>(
                Registries.DENSITY_FUNCTION, com.mojang.serialization.Lifecycle.experimental());
        densityFunctions.register(
                ResourceKey.create(Registries.DENSITY_FUNCTION, new ResourceLocation("minecraft:test_const")),
                DensityFunctions.constant(0.25), com.mojang.serialization.Lifecycle.stable());
        root.register((ResourceKey) Registries.NOISE, noises, com.mojang.serialization.Lifecycle.stable());
        root.register((ResourceKey) Registries.DENSITY_FUNCTION, densityFunctions, com.mojang.serialization.Lifecycle.stable());
        return net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(root);
    }

    @Test
    void wrapNoiseRouterDecodesRegistryNameReferences() {
        // Registry references inside the function (a named noise, a named
        // density function) only resolve through RegistryOps — the codec
        // must be the holder-helper codec, not the direct one.
        var ops = net.minecraft.resources.RegistryOps.create(JsonOps.INSTANCE, accessWithDensityAndNoise());

        var noiseRef = assertInstanceOf(WorldgenInjection.WrapNoiseRouter.class,
                WorldgenInjection.CODEC.parse(ops, JsonParser.parseString(
                                "{\"type\":\"isekai_api:wrap_noise_router\",\"dimensions\":[\"minecraft:overworld\"],"
                                        + "\"target\":\"final_density\",\"operation\":\"multiply\","
                                        + "\"function\":{\"type\":\"minecraft:noise\",\"noise\":\"minecraft:ridge\","
                                        + "\"xz_scale\":1.0,\"y_scale\":1.0}}"))
                        .getOrThrow(true, msg -> { throw new AssertionError("noise-name decode failed: " + msg); }));
        assertTrue(noiseRef.function() != null);

        var namedRef = assertInstanceOf(WorldgenInjection.WrapNoiseRouter.class,
                WorldgenInjection.CODEC.parse(ops, JsonParser.parseString(
                                "{\"type\":\"isekai_api:wrap_noise_router\",\"dimensions\":[\"minecraft:overworld\"],"
                                        + "\"target\":\"ridges\",\"operation\":\"replace\","
                                        + "\"function\":\"minecraft:test_const\"}"))
                        .getOrThrow(true, msg -> { throw new AssertionError("density-name decode failed: " + msg); }));
        assertTrue(namedRef.function() != null);
    }

    @Test
    void emptyDimensionsDecodeButMeanNowhere() {
        var decoded = assertInstanceOf(WorldgenInjection.ReplaceBiomeFully.class, decode(
                "{\"type\":\"isekai_api:replace_fully\",\"dimensions\":[],"
                        + "\"targets\":[\"minecraft:plains\"],\"replacement\":\"minecraft:desert\"}"));
        assertTrue(decoded.dimensions().isEmpty());
    }

    @Test
    void unknownTypeAndMissingDimensionsAreRejected() {
        assertThrows(RuntimeException.class, () -> decode(
                "{\"type\":\"isekai_api:teleport_biomes\",\"dimensions\":[\"minecraft:overworld\"]}"));
        assertThrows(AssertionError.class, () -> decode(
                "{\"type\":\"isekai_api:replace_fully\","
                        + "\"targets\":[\"minecraft:plains\"],\"replacement\":\"minecraft:desert\"}"));
        assertThrows(AssertionError.class, () -> decode(
                "{\"type\":\"isekai_api:add_surface_rule\",\"dimensions\":[\"minecraft:overworld\"],"
                        + "\"placement\":\"sideways\","
                        + "\"rule\":{\"type\":\"minecraft:block\",\"result_state\":{\"Name\":\"minecraft:stone\"}}}"));
    }
}
