package com.kuronami.isekaiapi.gametest;

import com.google.gson.JsonParser;
import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.biomesource.BiomeZone;
import com.kuronami.isekaiapi.api.injection.LoadPredicate;
import com.kuronami.isekaiapi.api.injection.WorldgenInjection;
import com.kuronami.isekaiapi.api.remap.BiomeSelection;
import com.kuronami.isekaiapi.impl.injection.BiomePointsApplier;
import com.kuronami.isekaiapi.impl.injection.CoexistenceBiomeSource;
import com.kuronami.isekaiapi.impl.injection.NoiseSettingsRebuilder;
import com.kuronami.isekaiapi.impl.injection.NoiseSettingsReplaceable;
import com.kuronami.isekaiapi.impl.injection.WorldgenInjectionApplier;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Coexistence layer against real registries: rebuilt noise settings keep
 * their original stability key, the delegating biome source answers on real
 * holders, added climate points win lookups through the rebuilt index, and
 * an empty declaration registry leaves the overworld generator untouched.
 */
@GameTestHolder(IsekaiApi.MODID)
public final class CoexistenceInjectionGameTests {

    private CoexistenceInjectionGameTests() {}

    private static ResourceKey<Biome> biomeKey(String path) {
        return ResourceKey.create(Registries.BIOME, ResourceLocation.parse(path));
    }

    private static void assertBiome(GameTestHelper helper, Holder<Biome> biome, String expectedPath) {
        String key = biome.unwrapKey().map(k -> k.location().toString()).orElse("<direct>");
        if (!key.equals(expectedPath)) {
            helper.fail("expected biome " + expectedPath + " but got " + key,
                    net.minecraft.core.BlockPos.ZERO);
        }
    }

    private static BiomeSource decodeSource(GameTestHelper helper, String json) {
        return BiomeSource.CODEC
                .parse(RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess()),
                        JsonParser.parseString(json))
                .getOrThrow(msg -> new AssertionError("biome source did not decode: " + msg));
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "empty3x3x3")
    public static void rebuiltSettingsKeepTheOriginalStableKey(GameTestHelper helper) {
        var registryAccess = helper.getLevel().registryAccess();
        var overworldStem = registryAccess.lookupOrThrow(Registries.LEVEL_STEM)
                .get(LevelStem.OVERWORLD)
                .orElseThrow(() -> new AssertionError("overworld stem missing"))
                .value();
        Holder<NoiseGeneratorSettings> originalHolder = registryAccess
                .lookupOrThrow(Registries.NOISE_SETTINGS)
                .get(NoiseGeneratorSettings.OVERWORLD)
                .orElseThrow(() -> new AssertionError("overworld noise settings missing"));

        // A fresh generator over the real holder: mutating it cannot disturb
        // the running overworld generator other tests share.
        var generator = new NoiseBasedChunkGenerator(overworldStem.generator().getBiomeSource(), originalHolder);
        if (!generator.stable(NoiseGeneratorSettings.OVERWORLD)) {
            helper.fail("a generator constructed with the overworld holder must start stable",
                    net.minecraft.core.BlockPos.ZERO);
        }

        var surface = new WorldgenInjection.AddSurfaceRule(
                List.of(Level.OVERWORLD), 0, LoadPredicate.ALWAYS,
                WorldgenInjection.AddSurfaceRule.Placement.PREPEND,
                SurfaceRules.state(Blocks.STONE.defaultBlockState()));
        var wrap = new WorldgenInjection.WrapNoiseRouter(
                List.of(Level.OVERWORLD), 0, LoadPredicate.ALWAYS,
                WorldgenInjection.WrapNoiseRouter.RouterField.FINAL_DENSITY,
                WorldgenInjection.WrapNoiseRouter.Operation.MULTIPLY,
                DensityFunctions.constant(1.0));
        var rebuilt = NoiseSettingsRebuilder.rebuild(originalHolder.value(), List.of(surface), List.of(wrap));

        ((NoiseSettingsReplaceable) (Object) generator).isekai$replaceSettings(Holder.direct(rebuilt));

        if (generator.generatorSettings().value() != rebuilt) {
            helper.fail("generator must carry the rebuilt settings", net.minecraft.core.BlockPos.ZERO);
        }
        if (!generator.stable(NoiseGeneratorSettings.OVERWORLD)) {
            helper.fail("stable(overworld) must survive a direct-holder swap: the original key is "
                    + "remembered even though the rebuilt settings are keyless",
                    net.minecraft.core.BlockPos.ZERO);
        }
        if (generator.stable(NoiseGeneratorSettings.NETHER)) {
            helper.fail("stable(nether) must stay false on an overworld-keyed generator",
                    net.minecraft.core.BlockPos.ZERO);
        }
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "empty3x3x3")
    public static void coexistenceSourceAnswersOnRealHolders(GameTestHelper helper) {
        BiomeSource base = decodeSource(helper,
                "{\"type\":\"minecraft:fixed\",\"biome\":\"minecraft:plains\"}");
        var biomeLookup = helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);

        var injections = List.of(
                Map.entry(ResourceLocation.parse("test:force"),
                        (WorldgenInjection) new WorldgenInjection.ForceBiomePlacement(
                                List.of(Level.OVERWORLD), 0, LoadPredicate.ALWAYS,
                                biomeKey("minecraft:jungle"),
                                new BiomeZone.ChunkBox(0, 0, 0, 0))),
                Map.entry(ResourceLocation.parse("test:partial"),
                        (WorldgenInjection) new WorldgenInjection.ReplaceBiomePartially(
                                List.of(Level.OVERWORLD), 0, LoadPredicate.ALWAYS,
                                BiomeSelection.ofKeys(Set.of(biomeKey("minecraft:plains"))),
                                biomeKey("minecraft:savanna"), new BiomeZone.Always())),
                Map.entry(ResourceLocation.parse("test:fully"),
                        (WorldgenInjection) new WorldgenInjection.ReplaceBiomeFully(
                                List.of(Level.OVERWORLD), 0, LoadPredicate.ALWAYS,
                                BiomeSelection.ofKeys(Set.of(biomeKey("minecraft:plains"))),
                                biomeKey("minecraft:cherry_grove"))));
        var source = CoexistenceBiomeSource.fromInjections(base, injections,
                key -> biomeLookup.get(key).map(h -> (Holder<Biome>) h))
                .orElseThrow(() -> new AssertionError("coexistence source did not build"));

        Climate.Sampler sampler = helper.getLevel().getChunkSource().randomState().sampler();
        // Chunk (0,0): force wins. Elsewhere partial wins over fully.
        assertBiome(helper, source.getNoiseBiome(1, 0, 1, sampler), "minecraft:jungle");
        assertBiome(helper, source.getNoiseBiome(20, 0, 20, sampler), "minecraft:savanna");

        boolean hasCherry = source.possibleBiomes().stream()
                .anyMatch(b -> b.unwrapKey().map(k -> k.location().toString())
                        .orElse("").equals("minecraft:cherry_grove"));
        if (!hasCherry) {
            helper.fail("possibleBiomes must include every replacement biome",
                    net.minecraft.core.BlockPos.ZERO);
        }
        source.bindWorldSeed(42L);
        if (!source.isBound()) {
            helper.fail("bindWorldSeed must mark the coexistence source bound",
                    net.minecraft.core.BlockPos.ZERO);
        }
        assertBiome(helper, source.getNoiseBiome(1, 0, 1, sampler), "minecraft:jungle");
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "empty3x3x3")
    public static void addedClimatePointWinsThroughTheRebuiltIndex(GameTestHelper helper) {
        String point = "\"parameters\":{\"temperature\":[-1.0,-1.0],\"humidity\":[0.0,0.0],"
                + "\"continentalness\":[0.0,0.0],\"erosion\":[0.0,0.0],\"depth\":[0.0,0.0],"
                + "\"weirdness\":[0.0,0.0],\"offset\":0.0}";
        BiomeSource decoded = decodeSource(helper,
                "{\"type\":\"minecraft:multi_noise\",\"biomes\":[{"
                        + point + ",\"biome\":\"minecraft:plains\"}]}");
        if (!(decoded instanceof MultiNoiseBiomeSource multi)) {
            helper.fail("expected a multi-noise source, got " + decoded.getClass().getSimpleName(),
                    net.minecraft.core.BlockPos.ZERO);
            return;
        }
        var biomeLookup = helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        var added = new WorldgenInjection.AddBiomePoints.ClimatePointEntry(
                new Climate.ParameterPoint(
                        Climate.Parameter.point(1.0f),
                        Climate.Parameter.point(0.0f),
                        Climate.Parameter.point(0.0f),
                        Climate.Parameter.point(0.0f),
                        Climate.Parameter.point(0.0f),
                        Climate.Parameter.point(0.0f),
                        0L),
                biomeKey("minecraft:jungle"));

        boolean applied = BiomePointsApplier.apply(multi, List.of(added), biomeLookup);
        if (!applied) {
            helper.fail("add_points must apply to a direct multi-noise table",
                    net.minecraft.core.BlockPos.ZERO);
        }
        var atJungle = new Climate.TargetPoint(
                Climate.quantizeCoord(1.0f), 0, 0, 0, 0, 0);
        assertBiome(helper, multi.getNoiseBiome(atJungle), "minecraft:jungle");
        var atPlains = new Climate.TargetPoint(
                Climate.quantizeCoord(-0.5f), 0, 0, 0, 0, 0);
        assertBiome(helper, multi.getNoiseBiome(atPlains), "minecraft:plains");

        // A second application of the same row is a no-op (dedupe guard).
        if (BiomePointsApplier.apply(multi, List.of(added), biomeLookup)) {
            helper.fail("re-applying the same climate row must be a no-op",
                    net.minecraft.core.BlockPos.ZERO);
        }
        // Non-multi-noise sources are skipped, not crashed on.
        BiomeSource fixed = decodeSource(helper,
                "{\"type\":\"minecraft:fixed\",\"biome\":\"minecraft:plains\"}");
        if (BiomePointsApplier.apply(fixed, List.of(added), biomeLookup)) {
            helper.fail("add_points on a fixed source must be skipped",
                    net.minecraft.core.BlockPos.ZERO);
        }
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "empty3x3x3")
    public static void noDeclarationsLeavesTheOverworldGeneratorUntouched(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var before = overworldGenerator(helper).getBiomeSource();
        WorldgenInjectionApplier.applyAll(server);
        var after = overworldGenerator(helper).getBiomeSource();
        if (after != before) {
            helper.fail("with no registered declarations the applier must not wrap the "
                    + "overworld biome source (before=" + before.getClass().getSimpleName()
                    + ", after=" + after.getClass().getSimpleName() + ")",
                    net.minecraft.core.BlockPos.ZERO);
        }
        helper.succeed();
    }

    private static net.minecraft.world.level.chunk.ChunkGenerator overworldGenerator(GameTestHelper helper) {
        return helper.getLevel().registryAccess().lookupOrThrow(Registries.LEVEL_STEM)
                .get(LevelStem.OVERWORLD)
                .orElseThrow(() -> new AssertionError("overworld stem missing"))
                .value().generator();
    }
}
