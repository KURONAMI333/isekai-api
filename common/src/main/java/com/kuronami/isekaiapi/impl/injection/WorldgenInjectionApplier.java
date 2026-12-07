package com.kuronami.isekaiapi.impl.injection;

import com.google.common.base.Suppliers;
import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.Isekai;
import com.kuronami.isekaiapi.api.injection.WorldgenInjection;
import com.kuronami.isekaiapi.mixin.ChunkGeneratorBiomeSourceAccessor;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;

/**
 * Server-start orchestrator for the coexistence layer. Runs once, after the
 * loader's biome-modifier pass and before any level is created, and applies
 * every active declaration dimension by dimension:
 *
 * <ol>
 *   <li>{@code add_points} onto the (still unwrapped) multi-noise source;</li>
 *   <li>biome replacements by wrapping the generator's biome source in a
 *       {@link CoexistenceBiomeSource} and rebuilding its feature-steps
 *       supplier;</li>
 *   <li>surface rules and router wraps in a single rebuilt noise settings.</li>
 * </ol>
 *
 * <p>With no active declaration (none registered, or every predicate false)
 * the method returns before touching a single generator — a plain Isekai API
 * install leaves vanilla generation byte-for-byte alone. Application is
 * idempotent per generator object: repeating the call (the Fabric pass runs
 * at both starting and started) never double-wraps a source or double-adds a
 * rule. A declaration that fails (unresolvable biome, wrong generator type)
 * is logged and skipped; one bad dimension never stops the server.
 *
 * <p>Declarations are sorted by priority, then declaration id, so the same
 * datapack set always produces the same generator composition.
 */
@ApiStatus.Internal
public final class WorldgenInjectionApplier {

    /** Deterministic application order: priority ascending, then id. */
    private static final Comparator<Map.Entry<ResourceLocation, WorldgenInjection>> ORDER =
            Comparator.<Map.Entry<ResourceLocation, WorldgenInjection>>comparingInt(e -> e.getValue().priority())
                    .thenComparing(e -> e.getKey().toString());

    private static final Set<ChunkGenerator> BIOME_WRAPPED =
            Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));
    private static final Set<ChunkGenerator> SETTINGS_REBUILT =
            Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));

    private WorldgenInjectionApplier() {}

    /** Apply every active declaration against {@code server}'s level stems. */
    public static synchronized void applyAll(MinecraftServer server) {
        if (server == null) return;

        List<Map.Entry<ResourceLocation, WorldgenInjection>> active = new ArrayList<>();
        for (Map.Entry<ResourceLocation, WorldgenInjection> entry : Isekai.injections().all().entrySet()) {
            boolean holds;
            try {
                holds = entry.getValue().predicate().test();
            } catch (RuntimeException e) {
                IsekaiApi.LOGGER.warn("[Isekai] coexistence injection {}: predicate evaluation "
                        + "failed ({}); declaration skipped", entry.getKey(), e.toString());
                continue;
            }
            if (holds) active.add(entry);
        }
        if (active.isEmpty()) {
            IsekaiApi.LOGGER.debug("[Isekai] coexistence injections: none active, vanilla worldgen untouched");
            return;
        }
        active.sort(ORDER);

        var registryAccess = server.registryAccess();
        var biomeLookup = registryAccess.lookupOrThrow(Registries.BIOME);
        var stems = registryAccess.lookupOrThrow(Registries.LEVEL_STEM).listElements().toList();

        for (var stem : stems) {
            ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, stem.key().location());
            List<Map.Entry<ResourceLocation, WorldgenInjection>> forDimension = active.stream()
                    .filter(e -> e.getValue().dimensions().contains(dimension))
                    .toList();
            if (forDimension.isEmpty()) continue;

            ChunkGenerator generator = stem.value().generator();
            try {
                applyPoints(generator, forDimension, biomeLookup);
            } catch (RuntimeException e) {
                IsekaiApi.LOGGER.warn("[Isekai] add_points failed for {}: {}; points skipped",
                        dimension.location(), e.toString());
            }
            try {
                applyBiomeReplacements(server, generator, forDimension, biomeLookup);
            } catch (RuntimeException e) {
                IsekaiApi.LOGGER.warn("[Isekai] biome replacement failed for {}: {}; "
                        + "biome source left as-is", dimension.location(), e.toString());
            }
            try {
                applySettings(generator, dimension, forDimension);
            } catch (RuntimeException e) {
                IsekaiApi.LOGGER.warn("[Isekai] surface/router injection failed for {}: {}; "
                        + "noise settings left as-is", dimension.location(), e.toString());
            }
        }
        IsekaiApi.LOGGER.info("[Isekai] coexistence injections applied: {} active declaration(s)",
                active.size());
    }

    /** Forget every applied mark. Called when the server stops. */
    public static synchronized void clear() {
        BIOME_WRAPPED.clear();
        SETTINGS_REBUILT.clear();
        BiomePointsApplier.clearApplied();
    }

    private static void applyPoints(ChunkGenerator generator,
                                    List<Map.Entry<ResourceLocation, WorldgenInjection>> forDimension,
                                    net.minecraft.core.HolderGetter<net.minecraft.world.level.biome.Biome> biomeLookup) {
        for (Map.Entry<ResourceLocation, WorldgenInjection> entry : forDimension) {
            if (entry.getValue() instanceof WorldgenInjection.AddBiomePoints addPoints) {
                BiomePointsApplier.apply(generator.getBiomeSource(), addPoints.points(), biomeLookup);
            }
        }
    }

    private static void applyBiomeReplacements(
            MinecraftServer server, ChunkGenerator generator,
            List<Map.Entry<ResourceLocation, WorldgenInjection>> forDimension,
            net.minecraft.core.HolderGetter<net.minecraft.world.level.biome.Biome> biomeLookup) {
        if (BIOME_WRAPPED.contains(generator)) return;
        // Unwrap a coexistence source a previous pass left behind (only
        // reachable if the guard above was cleared mid-life): re-wrapping our
        // own wrapper would double the evaluation layers for no benefit.
        var current = generator.getBiomeSource();
        var delegate = current instanceof CoexistenceBiomeSource coexistence
                ? coexistence.delegate() : current;

        var wrapped = CoexistenceBiomeSource.fromInjections(delegate, forDimension,
                key -> biomeLookup.get(key).map(holder -> (Holder<net.minecraft.world.level.biome.Biome>) holder));
        if (wrapped.isEmpty()) return;
        var source = wrapped.get();

        worldSeed(server).ifPresent(source::bindWorldSeed);
        var access = (ChunkGeneratorBiomeSourceAccessor) (Object) generator;
        access.isekai$setBiomeSource(source);
        // Rebuild the memoized feature steps from the wrapped source's biome
        // set, so replacement biomes join the step sorting. (Vanilla has no
        // refresh hook; the supplier is rebuilt directly.)
        var targets = new ArrayList<>(source.possibleBiomes());
        access.isekai$setFeaturesPerStep(Suppliers.memoize(() ->
                FeatureSorter.buildFeaturesPerStep(targets,
                        holder -> holder.value().getGenerationSettings().features(), true)));
        BIOME_WRAPPED.add(generator);
        IsekaiApi.LOGGER.info("[Isekai] coexistence biome source installed on {} ({} replacement rule(s))",
                generator.getClass().getSimpleName(), source.entries().size());
    }

    private static void applySettings(ChunkGenerator generator, ResourceKey<Level> dimension,
                                      List<Map.Entry<ResourceLocation, WorldgenInjection>> forDimension) {
        List<WorldgenInjection.AddSurfaceRule> surfaceRules = new ArrayList<>();
        List<WorldgenInjection.WrapNoiseRouter> routerWraps = new ArrayList<>();
        for (Map.Entry<ResourceLocation, WorldgenInjection> entry : forDimension) {
            switch (entry.getValue()) {
                case WorldgenInjection.AddSurfaceRule rule -> surfaceRules.add(rule);
                case WorldgenInjection.WrapNoiseRouter wrap -> routerWraps.add(wrap);
                default -> { /* biome-side declarations handled elsewhere */ }
            }
        }
        if (surfaceRules.isEmpty() && routerWraps.isEmpty()) return;
        if (SETTINGS_REBUILT.contains(generator)) return;
        if (!(generator instanceof NoiseBasedChunkGenerator noiseGenerator)) {
            IsekaiApi.LOGGER.warn("[Isekai] surface/router injection for {} skipped: generator {} "
                    + "is not noise-based, so it has no noise settings to rebuild",
                    dimension.location(), generator.getClass().getSimpleName());
            return;
        }
        var originalHolder = noiseGenerator.generatorSettings();
        var rebuilt = NoiseSettingsRebuilder.rebuild(originalHolder.value(), surfaceRules, routerWraps);
        if (rebuilt == originalHolder.value()) return;
        var replaceable = (NoiseSettingsReplaceable) (Object) noiseGenerator;
        replaceable.isekai$replaceSettings(Holder.direct(rebuilt));
        SETTINGS_REBUILT.add(generator);
        IsekaiApi.LOGGER.info("[Isekai] coexistence noise settings rebuilt for {} "
                + "({} surface rule(s), {} router wrap(s)); original settings key preserved for stability",
                dimension.location(), surfaceRules.size(), routerWraps.size());
    }

    /**
     * The world seed when the loaded world data carries it openly. The level
     * load hooks bind again with the level's own seed, so missing here only
     * means zones start unbound until their level loads.
     */
    private static OptionalLong worldSeed(MinecraftServer server) {
        try {
            if (server.getWorldData() instanceof net.minecraft.world.level.storage.PrimaryLevelData primary) {
                return OptionalLong.of(primary.worldGenOptions().seed());
            }
        } catch (RuntimeException ignored) {
            // fall through to the level-load binding
        }
        return OptionalLong.empty();
    }
}
