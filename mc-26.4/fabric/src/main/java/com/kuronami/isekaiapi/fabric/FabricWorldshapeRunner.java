package com.kuronami.isekaiapi.fabric;

import com.google.common.base.Suppliers;
import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.Isekai;
import com.kuronami.isekaiapi.api.remap.LayeredDescriptor;
import com.kuronami.isekaiapi.api.remap.WorldshapeDescriptor;
import com.kuronami.isekaiapi.biomemodifier.WorldshapeApplier;
import com.kuronami.isekaiapi.biomemodifier.phase.AddPhase;
import com.kuronami.isekaiapi.biomemodifier.phase.BiomeMatcher;
import com.kuronami.isekaiapi.biomesource.OverrideBiomeSource;
import com.kuronami.isekaiapi.biomesource.RuleBiomeSource;
import com.kuronami.isekaiapi.fabric.mixin.ChunkGeneratorAccessor;
import com.kuronami.isekaiapi.fabric.mixin.StructureAccessor;
import com.kuronami.isekaiapi.impl.CarverScope;
import com.kuronami.isekaiapi.impl.ChunkDimensionIndex;
import com.kuronami.isekaiapi.impl.DimensionFeatureScope;
import com.kuronami.isekaiapi.impl.IsekaiHealth;
import com.kuronami.isekaiapi.impl.IsekaiInternal;
import com.kuronami.isekaiapi.impl.MobSpawnScope;
import com.kuronami.isekaiapi.impl.injection.CoexistenceBiomeSource;
import com.kuronami.isekaiapi.impl.injection.WorldgenInjectionApplier;
import com.kuronami.isekaiapi.impl.VanillaRuleSnapshot;
import com.kuronami.isekaiapi.network.AtmosphereSyncServer;
import com.kuronami.isekaiapi.platform.IsekaiPlatforms;
import com.kuronami.isekaiapi.platform.fabric.FabricBiomeEditSink;
import com.kuronami.isekaiapi.platform.fabric.FabricIsekaiPlatform;
import com.kuronami.isekaiapi.registry.IsekaiDispatch;
import com.kuronami.isekaiapi.structure.IsekaiStructures;
import com.kuronami.isekaiapi.survey.BiomeSurveyRun;
import com.kuronami.isekaiapi.survey.BlockSurveyRun;
import com.kuronami.isekaiapi.surfacerule.WorldshapeDefaultBlockRule;
import com.kuronami.isekaiapi.surfacerule.WorldshapeSurfaceTopRule;
import com.kuronami.isekaiapi.validation.IsekaiValidator;
import com.kuronami.isekaiapi.validation.RegistryRefChecker;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSpawnOverride;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Fabric counterpart of the NeoForge biome/structure modifier pass plus the
 * snapshot lifecycle. NeoForge applies worldshapes through datapack-bound
 * modifiers during registry build; Fabric has no such hook, so this runner
 * performs the same writes directly against the registered biome/structure
 * singletons:
 *
 * <ol>
 *   <li>snapshot the pre-edit generation settings (platform cache),</li>
 *   <li>scan + publish the vanilla rule snapshot,</li>
 *   <li>for every active dimension, resolve each biome's descriptor exactly like
 *       {@code ApplyWorldshapeRefBiomeModifier} (first matching layer, else the
 *       single active descriptor) and run ADD → REMOVE → MODIFY through a
 *       {@link FabricBiomeEditSink},</li>
 *   <li>rebuild every generator's {@code featuresPerStep} from the edited
 *       settings, and merge structure spawn overrides into the structure
 *       registry.</li>
 * </ol>
 *
 * <p>The pass runs on {@code SERVER_STARTING} and again on {@code SERVER_STARTED}.
 * The starting pass is the one that matters: spawn-area chunks are generated
 * before {@code SERVER_STARTED} fires, so edits that land only there miss every
 * chunk around spawn (the dimensions iterated are therefore the declared ones,
 * not just the levels, which may not exist yet at starting). The started pass is
 * a safety repeat; the identity guard ({@link #APPLIED}) makes it a no-op for
 * pairs already applied, which matters because the scope recorders are not
 * idempotent (mob factors multiply, carver additions concatenate). A datapack
 * {@code /reload} recreates the biome instances pristine, so the reload handler
 * clears the applied marks and the recorded scopes, drops the snapshotted
 * originals, and re-runs the whole pass (NeoForge gets the same result because
 * its modifiers rebuild with the registries; see {@link #onDatapackReload}).
 *
 * <p><b>One biome, several dimensions.</b> A biome instance is shared by every
 * dimension that uses it, so when two dimensions' worldshapes both match the
 * same biome, their scoped effects (features, carvers, mob spawns) still apply
 * per dimension through the scope recorders, but the unscoped edits (climate,
 * special effects) land on the one shared instance and the <em>last</em>
 * dimension processed wins for those fields. {@code applies_to} is the tool for
 * keeping such dimensions apart.
 * @since 3.1.0
 */
@ApiStatus.Internal
public final class FabricWorldshapeRunner {

    private FabricWorldshapeRunner() {}

    /**
     * Biome instance -> descriptors already applied to it (the double-run guard).
     * Synchronized: passes run on the server thread while generation threads may
     * read scope state recorded against these marks.
     */
    private static final Map<Biome, Set<WorldshapeDescriptor>> APPLIED =
            Collections.synchronizedMap(new IdentityHashMap<>());

    /** Structures whose spawn overrides have been merged this run. */
    private static final Set<Structure> STRUCTURES_APPLIED =
            Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));

    /** Servers that already went through the startup diagnostics. */
    private static final Set<MinecraftServer> VALIDATED =
            Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));

    private static final Set<ResourceKey<Level>> WARNED =
            Collections.synchronizedSet(new HashSet<>());

    /** Whether any biome edit has been flushed; gates featuresPerStep rebuilds. */
    private static volatile boolean biomeEditsFlushed;

    private static FabricIsekaiPlatform platform() {
        return (FabricIsekaiPlatform) IsekaiPlatforms.get();
    }

    /** One full startup pass; safe to call repeatedly (see class javadoc). */
    public static void runPass(MinecraftServer server) {
        var platform = platform();
        platform.setCurrentServer(server);
        platform.snapshotOriginals(server);

        // A repeat pass must not rescan: the biome settings already hold the edits,
        // and scanning them would publish the remapped ranges as if they were the
        // vanilla snapshot the applier (and /isekai diagnostics) read.
        if (!biomeEditsFlushed) {
            var snapshot = VanillaRuleSnapshot.scan(server);
            IsekaiInternal.publishSnapshot(snapshot);
            IsekaiApi.LOGGER.info("[Isekai] Fabric pass: snapshot published (empty={}); declared dimensions={}",
                    snapshot.isEmpty(), Isekai.remap().getDeclaredDimensions().size());
        }

        if (applyWorldshapes(server)) biomeEditsFlushed = true;
        if (biomeEditsFlushed) refreshFeaturesPerStep(server);
        applyStructureOverrides(server);
        // Coexistence injections: the SERVER_STARTING pass runs before levels
        // are prepared, so wrapped generators are the ones generation samples.
        // The applier's per-generator guard makes the repeat passes no-ops.
        try {
            WorldgenInjectionApplier.applyAll(server);
        } catch (RuntimeException e) {
            IsekaiApi.LOGGER.error("[Isekai] Fabric coexistence injection pass failed; existing "
                    + "dimensions generate without injections this session", e);
        }

        if (server.isRunning()) validateAll(server);
    }

    /**
     * Datapack reload: the reload recreated the biome and structure instances
     * pristine, so everything recorded against the old instances must go and the
     * whole pass must run again against the new ones — refresh originals +
     * snapshot, re-apply the worldshapes and structure spawn overrides, rebuild
     * {@code featuresPerStep}, and re-sync every player's atmosphere (the Fabric
     * twins of SnapshotRefreshListener and OnDatapackSyncEvent). Without the
     * re-apply, chunks generated after a {@code /reload} would decorate with
     * unedited settings and the structure overrides would silently revert.
     */
    public static void onDatapackReload(MinecraftServer server, ResourceManager resourceManager, boolean success) {
        if (!success) return;
        // Drop every mark and scope recorded against the pre-reload instances, and
        // release the snapshotted originals so the pass re-snapshots the pristine
        // settings instead of trusting the previous world's instances.
        APPLIED.clear();
        STRUCTURES_APPLIED.clear();
        WARNED.clear();
        DimensionFeatureScope.clearAll();
        MobSpawnScope.clear();
        CarverScope.clearAll();
        var platform = platform();
        platform.setCurrentServer(server);
        platform.clearOriginals();
        biomeEditsFlushed = false;
        runPass(server);
        server.getPlayerList().getPlayers().forEach(AtmosphereSyncServer::sync);
    }

    /** Hand the world seed to rule/override biome sources (mirrors NeoForge's LevelEvent.Load). */
    public static void bindSeed(ServerLevel level) {
        BiomeSource biomeSource = level.getChunkSource().getGenerator().getBiomeSource();
        if (needsSeed(biomeSource)) {
            bind(biomeSource, level.getSeed());
            IsekaiApi.LOGGER.info("[Isekai] {}: biome source bound to the world seed ({})",
                    level.dimension().identifier(), biomeSource.getClass().getSimpleName());
        }
    }

    /**
     * Report any {@code isekai_api:rule} / {@code isekai_api:override} biome source that
     * reached a running server without a world seed (mirror of
     * {@code IsekaiLifecycle.onServerStarted}). Such a source falls back to the pattern it
     * would draw in a world seeded 0 — the same layout for every player — which is
     * invisible until two people compare screenshots, so one pass over the level list at
     * {@code SERVER_STARTED} is worth the warning.
     */
    public static void warnUnboundBiomeSources(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            BiomeSource biomeSource = level.getChunkSource().getGenerator().getBiomeSource();
            if (!needsSeed(biomeSource)) continue;
            String kind = biomeSource instanceof OverrideBiomeSource ? "override"
                    : biomeSource instanceof CoexistenceBiomeSource ? "coexistence" : "rule";
            IsekaiApi.LOGGER.warn("[Isekai] {}: {} biome source never received the world seed — "
                    + "its seed-dependent zones will draw the same pattern in every world. This "
                    + "dimension was created outside the normal level-load path.",
                    level.dimension().identifier(), kind);
        }
    }

    /** Mirror of the NeoForge ServerStopping cleanup, wired to the Fabric stop events. */
    public static void cleanup(MinecraftServer server) {
        // Drop any in-flight surveys parked on this server (mirrors NeoForgeSurveyEvents).
        BlockSurveyRun.onServerStopped(server);
        BiomeSurveyRun.onServerStopped(server);
        var platform = platform();
        platform.clearOriginals();
        platform.setCurrentServer(null);
        IsekaiInternal.invalidateSnapshot();
        IsekaiInternal.clearDeclarations();
        IsekaiInternal.clearInjections();
        WorldgenInjectionApplier.clear();
        DimensionFeatureScope.clearAll();
        MobSpawnScope.clear();
        CarverScope.clearAll();
        ChunkDimensionIndex.clear();
        AddPhase.clearWarnings();
        WorldshapeSurfaceTopRule.clearWarnings();
        WorldshapeDefaultBlockRule.clearWarnings();
        IsekaiDispatch.clearWarnings();
        IsekaiHealth.reset();
        APPLIED.clear();
        STRUCTURES_APPLIED.clear();
        VALIDATED.clear();
        WARNED.clear();
        biomeEditsFlushed = false;
    }

    private static boolean needsSeed(BiomeSource source) {
        if (source instanceof RuleBiomeSource rule) return !rule.isBound();
        if (source instanceof OverrideBiomeSource override) return !override.isBound();
        if (source instanceof CoexistenceBiomeSource coexistence) return !coexistence.isBound();
        return false;
    }

    private static void bind(BiomeSource source, long worldSeed) {
        if (source instanceof RuleBiomeSource rule) {
            rule.bindWorldSeed(worldSeed);
        } else if (source instanceof OverrideBiomeSource override) {
            override.bindWorldSeed(worldSeed);
        } else if (source instanceof CoexistenceBiomeSource coexistence) {
            coexistence.bindWorldSeed(worldSeed);
        }
    }

    /**
     * Walk every active dimension and every registered biome, applying the
     * resolved descriptor's phases through a per-biome sink. Returns whether
     * any biome was actually rewritten.
     */
    private static boolean applyWorldshapes(MinecraftServer server) {
        boolean changed = false;
        var biomes = server.registryAccess().lookupOrThrow(Registries.BIOME).listElements().toList();
        var levelStems = server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM);
        var levelKeys = server.levelKeys();
        var declared = Isekai.remap().getDeclaredDimensions();
        for (ResourceKey<Level> dimension : dimensionsToApply(server)) {
            // A declared dimension with neither a level stem nor a running level
            // (a typo, or a dimension a datapack names but never defines) has no
            // generator to edit against: warn once and skip its biome edits.
            if (!levelKeys.contains(dimension)
                    && levelStems.get(ResourceKey.create(Registries.LEVEL_STEM,
                            dimension.identifier())).isEmpty()) {
                warnUnknownDimensionOnce(dimension);
                continue;
            }
            var layers = Isekai.remap().getActiveLayers(dimension);
            var single = layers.isEmpty()
                    ? Isekai.remap().getActiveDescriptor(dimension).orElse(null)
                    : null;
            if (layers.isEmpty() && single == null) {
                // Only running dimensions are worth mentioning, and only when
                // some worldshape was declared at all: a library-only install
                // (no datapack worldshapes) must boot silently instead of
                // warning once per vanilla dimension on every start.
                if (levelKeys.contains(dimension)) {
                    if (declared.isEmpty()) {
                        debugMissingOnce(dimension);
                    } else {
                        warnMissingOnce(dimension);
                    }
                }
                continue;
            }
            for (var biome : biomes) {
                WorldshapeDescriptor descriptor = pickDescriptor(biome, layers, single);
                if (descriptor == null) continue;
                if (!BiomeMatcher.matches(descriptor, biome)) continue;
                if (hasApplied(biome.value(), descriptor)) continue;
                var sink = new FabricBiomeEditSink(biome.value());
                try {
                    WorldshapeApplier.applyAdd(descriptor, biome.key(), sink);
                    WorldshapeApplier.applyRemove(descriptor, biome.key(), sink);
                    WorldshapeApplier.applyModify(descriptor, biome, sink);
                    // Mark only after the phases and the flush succeeded: a
                    // failure must stay retryable on the next pass instead of
                    // being remembered as applied.
                    boolean flushed = sink.flush();
                    markApplied(biome.value(), descriptor);
                    if (flushed) changed = true;
                } catch (RuntimeException e) {
                    // The phases record scope state before the throw; drop this
                    // pair's partial records so neither later biomes nor a retry
                    // on the next pass inherit half-applied rules.
                    DimensionFeatureScope.forget(dimension, biome.key());
                    MobSpawnScope.forget(dimension, biome.key());
                    CarverScope.forget(dimension, biome.key());
                    IsekaiApi.LOGGER.error("[Isekai] Fabric worldshape pass failed for biome {} (dim {}): {}",
                            biome.key().identifier(), dimension.identifier(), e.toString(), e);
                }
            }
        }
        return changed;
    }

    /** Same resolution as ApplyWorldshapeRefBiomeModifier#pickDescriptorForBiome. */
    private static @Nullable WorldshapeDescriptor pickDescriptor(Holder<Biome> biome,
                                                                 List<LayeredDescriptor> layers,
                                                                 @Nullable WorldshapeDescriptor single) {
        if (!layers.isEmpty()) {
            for (var layer : layers) {
                if (BiomeMatcher.matches(layer.descriptor(), biome)) {
                    return layer.descriptor();
                }
            }
            return null;
        }
        return single;
    }

    /**
     * Dimensions whose worldshapes this pass must apply: every running level plus
     * every declared dimension the reload listeners registered. The declared set is
     * what lets the {@code SERVER_STARTING} pass (no levels yet) land its edits
     * before level creation and spawn-area generation; at {@code SERVER_STARTED}
     * the two sets coincide for vanilla dimensions.
     */
    private static Set<ResourceKey<Level>> dimensionsToApply(MinecraftServer server) {
        Set<ResourceKey<Level>> dimensions = new LinkedHashSet<>(server.levelKeys());
        dimensions.addAll(Isekai.remap().getDeclaredDimensions());
        return dimensions;
    }

    /** Whether {@code descriptor} already landed on {@code biome} in this run. */
    private static boolean hasApplied(Biome biome, WorldshapeDescriptor descriptor) {
        var set = APPLIED.get(biome);
        return set != null && set.contains(descriptor);
    }

    /** Record {@code descriptor} as applied to {@code biome}; called only after a successful flush. */
    private static void markApplied(Biome biome, WorldshapeDescriptor descriptor) {
        var set = APPLIED.computeIfAbsent(biome, ignored ->
                Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>())));
        set.add(descriptor);
    }

    private static void warnMissingOnce(ResourceKey<Level> dimension) {
        if (WARNED.add(dimension)) {
            IsekaiApi.LOGGER.warn(
                    "[Isekai] Fabric worldshape runner: no worldshape registered for {} at pass time. "
                            + "Check data/<ns>/isekai/worldshape/*.json declares this dimension.",
                    dimension.identifier());
        }
    }

    /** Debug-level twin of {@link #warnMissingOnce} for the no-worldshape-at-all install. */
    private static void debugMissingOnce(ResourceKey<Level> dimension) {
        if (WARNED.add(dimension)) {
            IsekaiApi.LOGGER.debug(
                    "[Isekai] Fabric worldshape runner: no worldshape registered for {}; "
                            + "no worldshapes are declared, so this dimension is left untouched.",
                    dimension.identifier());
        }
    }

    private static void warnUnknownDimensionOnce(ResourceKey<Level> dimension) {
        if (WARNED.add(dimension)) {
            IsekaiApi.LOGGER.warn(
                    "[Isekai] Fabric worldshape runner: dimension {} has no level stem and no "
                            + "running level, so its worldshape edits are skipped. "
                            + "Check the dimension id in data/<ns>/isekai/worldshape/*.json for a typo.",
                    dimension.identifier());
        }
    }

    /**
     * Rebuild every level generator's memoized featuresPerStep from the edited
     * biome settings, using each generator's own biome source as the target set
     * (the same universe vanilla builds from).
     */
    private static void refreshFeaturesPerStep(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            var generator = level.getChunkSource().getGenerator();
            var targets = new ArrayList<>(generator.getBiomeSource().possibleBiomes());
            ((ChunkGeneratorAccessor) generator).isekai$setFeaturesPerStep(Suppliers.memoize(() ->
                    FeatureSorter.buildFeaturesPerStep(targets,
                            holder -> holder.value().getGenerationSettings().features(), true)));
        }
    }

    /** All descriptors governing a dimension: every layer, or the single active one. */
    private static List<WorldshapeDescriptor> descriptorsFor(ResourceKey<Level> dimension) {
        var layers = Isekai.remap().getActiveLayers(dimension);
        if (!layers.isEmpty()) {
            var out = new ArrayList<WorldshapeDescriptor>(layers.size());
            for (LayeredDescriptor layer : layers) out.add(layer.descriptor());
            return out;
        }
        return Isekai.remap().getActiveDescriptor(dimension).map(List::of).orElse(List.of());
    }

    /**
     * Merge every active descriptor's structure spawn overrides into the
     * structure registry, replicating ApplyWorldshapeStructuresRefStructureModifier:
     * {@code replace} drops the category's existing override, then the config's
     * bounding box and spawns are set (appended on top when not replacing).
     */
    private static void applyStructureOverrides(MinecraftServer server) {
        Map<ResourceKey<Structure>, List<WorldshapeDescriptor.StructureSpawnConfig>> configsByStructure =
                new LinkedHashMap<>();
        for (ResourceKey<Level> dimension : dimensionsToApply(server)) {
            for (WorldshapeDescriptor descriptor : descriptorsFor(dimension)) {
                for (var config : descriptor.structureSpawnOverrides()) {
                    configsByStructure.computeIfAbsent(config.structure(), ignored -> new ArrayList<>())
                            .add(config);
                }
            }
        }
        if (configsByStructure.isEmpty()) return;

        var lookup = server.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        lookup.listElements().forEach(ref -> {
            var configs = configsByStructure.get(ref.key());
            if (configs == null) return;
            Structure structure = ref.value();
            if (STRUCTURES_APPLIED.contains(structure)) return;
            try {
                var access = (StructureAccessor) structure;
                var settings = access.isekai$settings();
                Map<MobCategory, StructureSpawnOverride> merged = new LinkedHashMap<>(settings.spawnOverrides());
                for (var config : configs) {
                    if (config.replace()) merged.remove(config.category());
                    var spawns = new ArrayList<net.minecraft.util.random.Weighted<MobSpawnSettings.SpawnerData>>();
                    var existing = merged.get(config.category());
                    if (existing != null) spawns.addAll(existing.spawns().unwrap());
                    for (var spawn : config.spawns()) {
                        spawns.add(new net.minecraft.util.random.Weighted<>(
                                new MobSpawnSettings.SpawnerData(
                                        spawn.type(),
                                        com.kuronami.isekaiapi.impl.MobSpawnScope.countOf(
                                                spawn.minCount(), spawn.maxCount())),
                                spawn.weight()));
                    }
                    merged.put(config.category(), new StructureSpawnOverride(
                            config.boundingBox(), WeightedList.of(spawns)));
                }
                access.isekai$setSettings(new Structure.StructureSettings(
                        settings.biomes(), merged, settings.step(), settings.terrainAdaptation()));
                // Mark only after the merged settings landed: a failed structure
                // stays retryable on the next pass and must not abort the others.
                STRUCTURES_APPLIED.add(structure);
                IsekaiApi.LOGGER.debug("[Isekai] applied {} spawn override config(s) to {}",
                        configs.size(), ref.key().identifier());
            } catch (RuntimeException e) {
                IsekaiApi.LOGGER.error("[Isekai] Fabric structure spawn override failed for {}: {}",
                        ref.key().identifier(), e.toString(), e);
            }
        });
    }

    // --- Startup diagnostics (mirrors IsekaiLifecycle.onServerAboutToStart) -------------

    private static void validateAll(MinecraftServer server) {
        if (!VALIDATED.add(server)) return;
        try {
            autoValidateAllNamespaces(server.getResourceManager());
        } catch (RuntimeException e) {
            // Too early in the lifecycle for the resource manager; retry on the next pass.
            VALIDATED.remove(server);
            IsekaiApi.LOGGER.debug("[Isekai] Fabric auto-validate deferred: {}", e.toString());
            return;
        }
        try {
            for (String warning : IsekaiValidator.validateWorldPresets(server.getResourceManager())) {
                IsekaiApi.LOGGER.warn("[Isekai] world_preset check: {}", warning);
            }
        } catch (RuntimeException e) {
            IsekaiApi.LOGGER.debug("[Isekai] world_preset check skipped: {}", e.toString());
        }
        checkActiveWorldshapeReferences(server);
        logIsekaiStructures(server);
    }

    private static void autoValidateAllNamespaces(ResourceManager rm) {
        Set<String> namespaces = new HashSet<>();
        for (var dir : new String[]{"isekai/worldshape", "isekai/layered_worldshape"}) {
            for (var id : rm.listResources(dir, p -> p.getPath().endsWith(".json")).keySet()) {
                namespaces.add(id.getNamespace());
            }
        }
        if (namespaces.isEmpty()) {
            IsekaiApi.LOGGER.info("[Isekai] auto-validate: no isekai/ datapack content found");
            return;
        }
        int totalErrors = 0;
        int totalFiles = 0;
        for (String ns : namespaces) {
            var result = IsekaiValidator.validateNamespace(ns, rm);
            totalFiles += result.filesChecked();
            totalErrors += result.errorsFound();
            for (String err : result.errors()) {
                IsekaiApi.LOGGER.warn("[Isekai] auto-validate({}): {}", ns, err);
            }
        }
        if (totalErrors == 0) {
            IsekaiApi.LOGGER.info("[Isekai] auto-validate: {} file(s) across {} namespace(s) — all OK",
                    totalFiles, namespaces.size());
        } else {
            IsekaiApi.LOGGER.warn("[Isekai] auto-validate: {} error(s) across {} file(s) in {} namespace(s) — see above",
                    totalErrors, totalFiles, namespaces.size());
        }
    }

    private static void checkActiveWorldshapeReferences(MinecraftServer server) {
        var dims = Isekai.remap().getDeclaredDimensions();
        int totalMissing = 0;
        for (var dim : dims) {
            try {
                var descriptor = Isekai.remap().getActiveDescriptor(dim).orElse(null);
                if (descriptor == null) continue;
                var missing = RegistryRefChecker.findMissing(descriptor, server);
                for (String entry : missing) {
                    IsekaiApi.LOGGER.warn("[Isekai] registry-ref check ({}): {}", dim.identifier(), entry);
                }
                totalMissing += missing.size();
            } catch (RuntimeException e) {
                IsekaiApi.LOGGER.error("[Isekai] registry-ref check ({}) aborted: {}",
                        dim.identifier(), e.toString());
            }
        }
        if (totalMissing == 0 && !dims.isEmpty()) {
            IsekaiApi.LOGGER.info("[Isekai] registry-ref check: {} dim(s), 0 missing references", dims.size());
        } else if (totalMissing > 0) {
            IsekaiApi.LOGGER.warn("[Isekai] registry-ref check: {} missing reference(s) across {} dim(s) — see above",
                    totalMissing, dims.size());
        }
    }

    private static void logIsekaiStructures(MinecraftServer server) {
        try {
            var structureLookup = server.registryAccess().lookupOrThrow(Registries.STRUCTURE);
            var grounded = IsekaiStructures.GROUNDED_TEMPLATE.get();
            var assembled = IsekaiStructures.ASSEMBLED.get();
            int[] n = {0};
            structureLookup.listElements().forEach(ref -> {
                var t = ref.value().type();
                if (t == grounded || t == assembled) {
                    IsekaiApi.LOGGER.info("[Isekai] world structure present: {} (type {})",
                            ref.key().identifier(), (t == grounded ? "grounded_template" : "assembled"));
                    n[0]++;
                }
            });
            IsekaiApi.LOGGER.info("[Isekai] {} structure(s) using isekai_api types loaded in this world", n[0]);
        } catch (RuntimeException e) {
            IsekaiApi.LOGGER.warn("[Isekai] structure-presence check failed: {}", e.toString());
        }
    }
}
