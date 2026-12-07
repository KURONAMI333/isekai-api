package com.kuronami.isekaiapi.impl.injection;

import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.Isekai;
import com.kuronami.isekaiapi.api.injection.WorldgenInjection;
import com.kuronami.isekaiapi.impl.IsekaiHealth;
import com.kuronami.isekaiapi.impl.IsekaiInternal;
import com.kuronami.isekaiapi.mixin.ChunkGeneratorBiomeSourceAccessor;
import com.kuronami.isekaiapi.mixin.HolderReferenceInvoker;
import com.kuronami.isekaiapi.platform.IsekaiPlatforms;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Server-start orchestrator for the coexistence layer. Runs once, after the
 * loader's biome-modifier pass and before any level is created, and applies
 * every active declaration dimension by dimension:
 *
 * <ol>
 *   <li>{@code add_points} onto the (still unwrapped) multi-noise source,
 *       refreshing its memoized possible-biome set;</li>
 *   <li>biome replacements by wrapping the generator's biome source in a
 *       {@link CoexistenceBiomeSource} and rebuilding its feature-steps
 *       supplier (also rebuilt for points-only dimensions, so added biomes
 *       decorate);</li>
 *   <li>surface rules and router wraps in a single rebuilt noise settings,
 *       carried by a holder that keeps the original registry key.</li>
 * </ol>
 *
 * <p>With no active declaration (none registered, or every predicate false)
 * the method returns before touching a single generator — a plain Isekai API
 * install leaves vanilla generation byte-for-byte alone. Application is
 * idempotent per generator object: repeating the call (the Fabric pass runs
 * at both starting and started) never double-wraps a source or double-adds a
 * rule. Once levels exist the pass refuses to apply anything new, because
 * structure state and random state have already captured the unedited
 * generator; a late call only logs that a restart is required.
 *
 * <p>Feature-step rebuilding is evaluated eagerly before any source swap: if
 * the replacement biome set produces a feature-order cycle, the swap is
 * skipped (WARN + degraded health) instead of surfacing as a crash at the
 * first decoration. The final log line reports applied / skipped / failed
 * declaration counts, and any failure marks the health state degraded.
 *
 * <p>Declarations are sorted by priority, then declaration id, so the same
 * datapack set always produces the same generator composition.
 */
@ApiStatus.Internal
public final class WorldgenInjectionApplier {

    /** Deterministic application order: priority ascending, then id. */
    private static final Comparator<Map.Entry<Identifier, WorldgenInjection>> ORDER =
            Comparator.<Map.Entry<Identifier, WorldgenInjection>>comparingInt(e -> e.getValue().priority())
                    .thenComparing(e -> e.getKey().toString());

    // Weak keys (ChunkGenerator does not override equals/hashCode, so these
    // are identity sets): a crashed server stop must not pin its generators
    // — and through them the whole registry graph — for the JVM's lifetime.
    private static final Set<ChunkGenerator> BIOME_WRAPPED =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final Set<ChunkGenerator> SETTINGS_REBUILT =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private WorldgenInjectionApplier() {}

    /** Mutable outcome counters for one {@link #applyAll} pass. */
    private static final class Tally {
        int applied;
        int skipped;
        int failed;
    }

    /** Apply every active declaration against {@code server}'s level stems. */
    public static synchronized void applyAll(MinecraftServer server) {
        if (server == null) return;

        // Datapack documents kept raw at reload time (registry references need
        // a live RegistryAccess) decode now, against the final registries.
        List<String> decodeFailures = IsekaiInternal.injectionsImpl().decodePending(server.registryAccess(), false);
        if (!decodeFailures.isEmpty()) {
            IsekaiApi.LOGGER.warn("[Isekai] coexistence injection decode failures at server start: {}",
                    decodeFailures);
            IsekaiHealth.markDegraded("coexistence injection decode failed for " + decodeFailures);
        }

        Tally tally = new Tally();
        List<Map.Entry<Identifier, WorldgenInjection>> active = new ArrayList<>();
        for (Map.Entry<Identifier, WorldgenInjection> entry : Isekai.injections().all().entrySet()) {
            boolean holds;
            try {
                holds = entry.getValue().predicate().test();
            } catch (RuntimeException e) {
                IsekaiApi.LOGGER.warn("[Isekai] coexistence injection {}: predicate evaluation "
                        + "failed ({}); declaration skipped", entry.getKey(), e.toString());
                tally.skipped++;
                continue;
            }
            if (holds) {
                active.add(entry);
            } else {
                tally.skipped++;
            }
        }
        if (active.isEmpty()) {
            IsekaiApi.LOGGER.debug("[Isekai] coexistence injections: none active, vanilla worldgen untouched");
            return;
        }

        active.sort(ORDER);

        var registryAccess = server.registryAccess();
        var biomeLookup = registryAccess.lookupOrThrow(Registries.BIOME);
        var stems = registryAccess.lookupOrThrow(Registries.LEVEL_STEM).listElements().toList();

        // Levels capture the generator (structure state, random state) at
        // creation; rewriting it afterwards leaves generation half-edited.
        // The starting pass is the only correct moment. A repeat pass with
        // nothing new to do (the Fabric started pass, the NeoForge
        // about-to-start rescue) stays quiet; genuinely new work arriving
        // after levels exist is refused with a restart warning.
        if (server.getAllLevels().iterator().hasNext() && hasPendingWork(stems, active, biomeLookup)) {
            IsekaiApi.LOGGER.warn("[Isekai] coexistence injections NOT applied: levels already exist "
                    + "(active declarations: {}). Restart the server (or reload the world) to apply them; "
                    + "editing generators now would leave structure/random state describing the "
                    + "unedited generation.", active.size());
            IsekaiHealth.markDegraded("coexistence injections arrived after level creation; "
                    + "restart required");
            return;
        }

        for (var stem : stems) {
            ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, stem.key().identifier());
            List<Map.Entry<Identifier, WorldgenInjection>> forDimension = active.stream()
                    .filter(e -> e.getValue().dimensions().contains(dimension))
                    .toList();
            if (forDimension.isEmpty()) continue;

            ChunkGenerator generator = stem.value().generator();
            boolean pointsAdded = false;
            try {
                pointsAdded = applyPoints(generator, forDimension, biomeLookup, tally);
            } catch (RuntimeException e) {
                IsekaiApi.LOGGER.warn("[Isekai] add_points failed for {}: {}; points skipped",
                        dimension.identifier(), e.toString());
                tally.failed += countKind(forDimension, WorldgenInjection.AddBiomePoints.class);
            }
            try {
                applyBiomeReplacements(server, generator, forDimension, biomeLookup, pointsAdded, tally);
            } catch (RuntimeException e) {
                IsekaiApi.LOGGER.warn("[Isekai] biome replacement failed for {}: {}; "
                        + "biome source left as-is", dimension.identifier(), e.toString());
                tally.failed += countReplacements(forDimension);
            }
            try {
                applySettings(server, generator, dimension, forDimension, tally);
            } catch (RuntimeException e) {
                IsekaiApi.LOGGER.warn("[Isekai] surface/router injection failed for {}: {}; "
                        + "noise settings left as-is", dimension.identifier(), e.toString());
                tally.failed += countKinds(forDimension,
                        WorldgenInjection.AddSurfaceRule.class, WorldgenInjection.WrapNoiseRouter.class);
            }
        }
        if (tally.applied == 0 && tally.failed == 0) {
            IsekaiApi.LOGGER.debug("[Isekai] coexistence injections: nothing new to apply "
                    + "(active: {}, skipped: {})", active.size(), tally.skipped);
        } else {
            IsekaiApi.LOGGER.info("[Isekai] coexistence injections: {} applied, {} skipped, {} failed "
                            + "declaration(s) ({} active)",
                    tally.applied, tally.skipped, tally.failed, active.size());
        }
        if (tally.failed > 0) {
            IsekaiHealth.markDegraded(tally.failed + " coexistence injection(s) failed to apply "
                    + "(see log)");
        }
    }

    /** Whether any active declaration still has unapplied work on its stems. */
    private static boolean hasPendingWork(
            List<net.minecraft.core.Holder.Reference<net.minecraft.world.level.dimension.LevelStem>> stems,
            List<Map.Entry<Identifier, WorldgenInjection>> active,
            net.minecraft.core.HolderGetter<net.minecraft.world.level.biome.Biome> biomeLookup) {
        for (var stem : stems) {
            ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, stem.key().identifier());
            List<Map.Entry<Identifier, WorldgenInjection>> forDimension = active.stream()
                    .filter(e -> e.getValue().dimensions().contains(dimension))
                    .toList();
            if (forDimension.isEmpty()) continue;
            ChunkGenerator generator = stem.value().generator();
            if (countReplacements(forDimension) > 0 && !BIOME_WRAPPED.contains(generator)) return true;
            if (countKinds(forDimension, WorldgenInjection.AddSurfaceRule.class,
                    WorldgenInjection.WrapNoiseRouter.class) > 0
                    && !SETTINGS_REBUILT.contains(generator)) return true;
            for (var entry : forDimension) {
                if (entry.getValue() instanceof WorldgenInjection.AddBiomePoints addPoints
                        && !BiomePointsApplier.fullyApplied(
                                generator.getBiomeSource(), addPoints.points(), biomeLookup)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Forget every applied mark. Called when the server stops. */
    public static synchronized void clear() {
        BIOME_WRAPPED.clear();
        SETTINGS_REBUILT.clear();
        BiomePointsApplier.clearApplied();
    }

    private static long countKind(List<Map.Entry<Identifier, WorldgenInjection>> entries,
                                  Class<?>... kinds) {
        long count = 0;
        for (var entry : entries) {
            for (Class<?> kind : kinds) {
                if (kind.isInstance(entry.getValue())) {
                    count++;
                    break;
                }
            }
        }
        return count;
    }

    private static long countKinds(List<Map.Entry<Identifier, WorldgenInjection>> entries,
                                   Class<?>... kinds) {
        return countKind(entries, kinds);
    }

    private static long countReplacements(List<Map.Entry<Identifier, WorldgenInjection>> entries) {
        return countKind(entries, WorldgenInjection.ForceBiomePlacement.class,
                WorldgenInjection.ReplaceBiomePartially.class, WorldgenInjection.ReplaceBiomeFully.class);
    }

    private static boolean applyPoints(ChunkGenerator generator,
                                       List<Map.Entry<Identifier, WorldgenInjection>> forDimension,
                                       net.minecraft.core.HolderGetter<net.minecraft.world.level.biome.Biome> biomeLookup,
                                       Tally tally) {
        boolean anyAdded = false;
        for (Map.Entry<Identifier, WorldgenInjection> entry : forDimension) {
            if (entry.getValue() instanceof WorldgenInjection.AddBiomePoints addPoints) {
                boolean added = BiomePointsApplier.apply(
                        generator.getBiomeSource(), addPoints.points(), biomeLookup);
                if (added) {
                    tally.applied++;
                    anyAdded = true;
                } else {
                    tally.skipped++;
                }
            }
        }
        return anyAdded;
    }

    private static void applyBiomeReplacements(
            MinecraftServer server, ChunkGenerator generator,
            List<Map.Entry<Identifier, WorldgenInjection>> forDimension,
            net.minecraft.core.HolderGetter<net.minecraft.world.level.biome.Biome> biomeLookup,
            boolean pointsAdded, Tally tally) {
        long replacementCount = countReplacements(forDimension);
        if (BIOME_WRAPPED.contains(generator)) {
            tally.skipped += replacementCount;
            return;
        }
        // Unwrap a coexistence source a previous pass left behind (only
        // reachable if the guard above was cleared mid-life): re-wrapping our
        // own wrapper would double the evaluation layers for no benefit.
        var current = generator.getBiomeSource();
        var delegate = current instanceof CoexistenceBiomeSource coexistence
                ? coexistence.delegate() : current;

        var wrapped = CoexistenceBiomeSource.fromInjections(delegate, forDimension,
                key -> biomeLookup.get(key).map(holder -> (Holder<net.minecraft.world.level.biome.Biome>) holder));
        if (wrapped.isEmpty()) {
            if (replacementCount > 0) {
                // No replacement survived resolution (each was logged at
                // resolve time); those declarations are skipped, not failed.
                tally.skipped += replacementCount;
            }
            if (pointsAdded) {
                // add_points only: the source instance is unchanged, but its
                // biome set grew — its features must join the step sorting
                // (the integrated server may already have memoized the old
                // supplier via validate()).
                rebuildFeatures(generator, tally);
            }
            return;
        }
        var source = wrapped.get();

        // Evaluate the feature sorting BEFORE swapping anything in: a
        // feature-order cycle must skip this dimension with the generator
        // untouched, not explode at the first decoration (validate / chunk
        // generation) with a half-applied source installed.
        var targets = new ArrayList<>(source.possibleBiomes());
        try {
            FeatureSorter.buildFeaturesPerStep(targets,
                    holder -> holder.value().getGenerationSettings().features(), true);
        } catch (RuntimeException e) {
            IsekaiApi.LOGGER.warn("[Isekai] coexistence biome source for {} skipped: feature "
                    + "ordering failed ({}); biome source left as-is",
                    generator.getClass().getSimpleName(), e.toString());
            IsekaiHealth.markDegraded("feature ordering failed for coexistence biome source: " + e);
            tally.failed += replacementCount;
            return;
        }

        worldSeed(server).ifPresent(source::bindWorldSeed);
        var access = (ChunkGeneratorBiomeSourceAccessor) (Object) generator;
        access.isekai$setBiomeSource(source);
        // Rebuild the feature steps from the wrapped source's biome set,
        // through the platform (loader-correct supplier type: Lazy on
        // NeoForge, memoized Supplier elsewhere).
        IsekaiPlatforms.get().refreshFeaturesPerStep(generator);
        BIOME_WRAPPED.add(generator);
        tally.applied += replacementCount;
        IsekaiApi.LOGGER.info("[Isekai] coexistence biome source installed on {} ({} replacement rule(s))",
                generator.getClass().getSimpleName(), source.entries().size());
    }

    /** Rebuild feature steps in place (points-only dimension), cycle-guarded. */
    private static void rebuildFeatures(ChunkGenerator generator, Tally tally) {
        var targets = new ArrayList<>(generator.getBiomeSource().possibleBiomes());
        try {
            FeatureSorter.buildFeaturesPerStep(targets,
                    holder -> holder.value().getGenerationSettings().features(), true);
        } catch (RuntimeException e) {
            IsekaiApi.LOGGER.warn("[Isekai] feature rebuild after add_points skipped for {}: {}",
                    generator.getClass().getSimpleName(), e.toString());
            IsekaiHealth.markDegraded("feature ordering failed after add_points: " + e);
            tally.failed++;
            return;
        }
        IsekaiPlatforms.get().refreshFeaturesPerStep(generator);
    }

    private static void applySettings(MinecraftServer server, ChunkGenerator generator,
                                      ResourceKey<Level> dimension,
                                      List<Map.Entry<Identifier, WorldgenInjection>> forDimension,
                                      Tally tally) {
        List<WorldgenInjection.AddSurfaceRule> surfaceRules = new ArrayList<>();
        List<WorldgenInjection.WrapNoiseRouter> routerWraps = new ArrayList<>();
        for (Map.Entry<Identifier, WorldgenInjection> entry : forDimension) {
            switch (entry.getValue()) {
                case WorldgenInjection.AddSurfaceRule rule -> surfaceRules.add(rule);
                case WorldgenInjection.WrapNoiseRouter wrap -> routerWraps.add(wrap);
                default -> { /* biome-side declarations handled elsewhere */ }
            }
        }
        long settingsCount = surfaceRules.size() + routerWraps.size();
        if (surfaceRules.isEmpty() && routerWraps.isEmpty()) return;
        if (SETTINGS_REBUILT.contains(generator)) {
            tally.skipped += settingsCount;
            return;
        }
        if (!(generator instanceof NoiseBasedChunkGenerator noiseGenerator)) {
            IsekaiApi.LOGGER.warn("[Isekai] surface/router injection for {} skipped: generator {} "
                    + "is not noise-based, so it has no noise settings to rebuild",
                    dimension.identifier(), generator.getClass().getSimpleName());
            tally.skipped += settingsCount;
            return;
        }
        var originalHolder = noiseGenerator.generatorSettings();
        var rebuilt = NoiseSettingsRebuilder.rebuild(originalHolder.value(), surfaceRules, routerWraps);
        if (rebuilt == originalHolder.value()) {
            tally.skipped += settingsCount;
            return;
        }
        var replaceable = (NoiseSettingsReplaceable) (Object) noiseGenerator;
        replaceable.isekai$replaceSettings(settingsHolderFor(originalHolder, rebuilt, server.registryAccess()));
        SETTINGS_REBUILT.add(generator);
        tally.applied += settingsCount;
        IsekaiApi.LOGGER.info("[Isekai] coexistence noise settings rebuilt for {} "
                + "({} surface rule(s), {} router wrap(s)); original settings key preserved for stability",
                dimension.identifier(), surfaceRules.size(), routerWraps.size());
    }

    /**
     * The holder a rebuilt noise settings travels in. When the original
     * holder is a registry reference with a key, the rebuilt settings are
     * bound into a fresh stand-alone holder carrying that same key and owner:
     * {@code generatorSettings().is(key)} / {@code unwrapKey()} / {@code stable}
     * keep answering for the original key (other mods' dimension checks keep
     * working), and the world-settings codec writes the key name only — no
     * inline settings blob, and nothing a removal of this mod could strand in
     * {@code level.dat}. Only an originally keyless holder falls back to a
     * direct holder.
     */
    public static Holder<NoiseGeneratorSettings> settingsHolderFor(Holder<NoiseGeneratorSettings> original,
                                                            NoiseGeneratorSettings rebuilt,
                                                            RegistryAccess access) {
        if (original instanceof Holder.Reference) {
            try {
                var key = original.unwrapKey();
                if (key.isPresent()) {
                    var owner = access.lookup(Registries.NOISE_SETTINGS)
                            .map(lookup -> (net.minecraft.core.HolderOwner<NoiseGeneratorSettings>) lookup)
                            .orElse(null);
                    if (owner != null) {
                        var standalone = Holder.Reference.createStandAlone(owner, key.get());
                        ((HolderReferenceInvoker) (Object) standalone).isekai$bindValue(rebuilt);
                        return standalone;
                    }
                }
            } catch (RuntimeException e) {
                // Fall through to the direct holder below.
                IsekaiApi.LOGGER.debug("[Isekai] keyed settings holder unavailable ({}); "
                        + "falling back to a direct holder", e.toString());
            }
        }
        return Holder.direct(rebuilt);
    }

    /**
     * The world seed from the server's world-gen settings, which are assigned
     * in the {@code MinecraftServer} constructor — available while modifiers
     * run, before any level is created. (Reading it off the overworld level
     * here would always miss: levels do not exist yet at this point.) The
     * level load hooks bind again with the level's own seed, so missing here
     * only means zones start unbound until their level loads.
     */
    private static OptionalLong worldSeed(MinecraftServer server) {
        try {
            var settings = server.getWorldGenSettings();
            if (settings != null) {
                return OptionalLong.of(settings.options().seed());
            }
        } catch (RuntimeException ignored) {
            // fall through to the level-load binding
        }
        return OptionalLong.empty();
    }
}
