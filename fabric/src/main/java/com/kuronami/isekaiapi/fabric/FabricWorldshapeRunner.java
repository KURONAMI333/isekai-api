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
import com.kuronami.isekaiapi.impl.VanillaRuleSnapshot;
import com.kuronami.isekaiapi.network.AtmosphereSyncServer;
import com.kuronami.isekaiapi.platform.IsekaiPlatforms;
import com.kuronami.isekaiapi.platform.fabric.FabricBiomeEditSink;
import com.kuronami.isekaiapi.platform.fabric.FabricIsekaiPlatform;
import com.kuronami.isekaiapi.registry.IsekaiDispatch;
import com.kuronami.isekaiapi.structure.IsekaiStructures;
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
import net.minecraft.util.random.WeightedRandomList;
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
 * reload only refreshes the snapshot and re-syncs atmospheres — the same
 * contract as NeoForge, where a reload does not re-run biome modifiers.
 * @since 3.1.0
 */
@ApiStatus.Internal
public final class FabricWorldshapeRunner {

    private FabricWorldshapeRunner() {}

    /** Biome instance -> descriptors already applied to it (the double-run guard). */
    private static final Map<Biome, Set<WorldshapeDescriptor>> APPLIED = new IdentityHashMap<>();

    /** Structures whose spawn overrides have been merged this run. */
    private static final Set<Structure> STRUCTURES_APPLIED =
            Collections.newSetFromMap(new IdentityHashMap<>());

    /** Servers that already went through the startup diagnostics. */
    private static final Set<MinecraftServer> VALIDATED =
            Collections.newSetFromMap(new IdentityHashMap<>());

    private static final Set<ResourceKey<Level>> WARNED = new HashSet<>();

    /** Whether any biome edit has been flushed; gates featuresPerStep rebuilds. */
    private static boolean biomeEditsFlushed;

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

        if (server.isRunning()) validateAll(server);
    }

    /**
     * Datapack reload: refresh originals + snapshot and re-sync every player's
     * atmosphere (the Fabric twins of SnapshotRefreshListener and
     * OnDatapackSyncEvent). Biome edits are not re-applied.
     */
    public static void onDatapackReload(MinecraftServer server, ResourceManager resourceManager, boolean success) {
        if (!success) return;
        var platform = platform();
        platform.setCurrentServer(server);
        platform.snapshotOriginals(server);
        // The reload recreated the biome instances pristine, so the next pass must
        // rescan and re-apply against them instead of trusting the flushed snapshot.
        biomeEditsFlushed = false;
        var snapshot = VanillaRuleSnapshot.scan(server);
        IsekaiInternal.publishSnapshot(snapshot);
        IsekaiApi.LOGGER.info("[Isekai] Fabric datapack reload: snapshot rebuilt (empty={})", snapshot.isEmpty());
        server.getPlayerList().getPlayers().forEach(AtmosphereSyncServer::sync);
    }

    /** Hand the world seed to rule/override biome sources (mirrors NeoForge's LevelEvent.Load). */
    public static void bindSeed(ServerLevel level) {
        BiomeSource biomeSource = level.getChunkSource().getGenerator().getBiomeSource();
        if (needsSeed(biomeSource)) {
            bind(biomeSource, level.getSeed());
            IsekaiApi.LOGGER.info("[Isekai] {}: biome source bound to the world seed ({})",
                    level.dimension().location(), biomeSource.getClass().getSimpleName());
        }
    }

    /** Mirror of the NeoForge ServerStopping cleanup, wired to the Fabric stop events. */
    public static void cleanup() {
        var platform = platform();
        platform.clearOriginals();
        platform.setCurrentServer(null);
        IsekaiInternal.invalidateSnapshot();
        IsekaiInternal.clearDeclarations();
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
        return false;
    }

    private static void bind(BiomeSource source, long worldSeed) {
        if (source instanceof RuleBiomeSource rule) {
            rule.bindWorldSeed(worldSeed);
        } else if (source instanceof OverrideBiomeSource override) {
            override.bindWorldSeed(worldSeed);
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
        var levelKeys = server.levelKeys();
        for (ResourceKey<Level> dimension : dimensionsToApply(server)) {
            var layers = Isekai.remap().getActiveLayers(dimension);
            var single = layers.isEmpty()
                    ? Isekai.remap().getActiveDescriptor(dimension).orElse(null)
                    : null;
            if (layers.isEmpty() && single == null) {
                // Only warn for dimensions the server actually runs; declared
                // dimensions always carry a descriptor by construction.
                if (levelKeys.contains(dimension)) {
                    warnMissingOnce(dimension);
                }
                continue;
            }
            for (var biome : biomes) {
                WorldshapeDescriptor descriptor = pickDescriptor(biome, layers, single);
                if (descriptor == null) continue;
                if (!BiomeMatcher.matches(descriptor, biome)) continue;
                if (!markApplied(biome.value(), descriptor)) continue;
                var sink = new FabricBiomeEditSink(biome.value());
                try {
                    WorldshapeApplier.applyAdd(descriptor, biome.key(), sink);
                    WorldshapeApplier.applyRemove(descriptor, biome.key(), sink);
                    WorldshapeApplier.applyModify(descriptor, biome, sink);
                    if (sink.flush()) changed = true;
                } catch (RuntimeException e) {
                    IsekaiApi.LOGGER.error("[Isekai] Fabric worldshape pass failed for biome {} (dim {}): {}",
                            biome.key().location(), dimension.location(), e.toString(), e);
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

    private static boolean markApplied(Biome biome, WorldshapeDescriptor descriptor) {
        var set = APPLIED.computeIfAbsent(biome, ignored -> Collections.newSetFromMap(new IdentityHashMap<>()));
        return set.add(descriptor);
    }

    private static void warnMissingOnce(ResourceKey<Level> dimension) {
        if (WARNED.add(dimension)) {
            IsekaiApi.LOGGER.warn(
                    "[Isekai] Fabric worldshape runner: no worldshape registered for {} at pass time. "
                            + "Check data/<ns>/isekai/worldshape/*.json declares this dimension.",
                    dimension.location());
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
            if (!STRUCTURES_APPLIED.add(structure)) return;
            var access = (StructureAccessor) structure;
            var settings = access.isekai$settings();
            Map<MobCategory, StructureSpawnOverride> merged = new LinkedHashMap<>(settings.spawnOverrides());
            for (var config : configs) {
                if (config.replace()) merged.remove(config.category());
                var spawns = new ArrayList<MobSpawnSettings.SpawnerData>();
                var existing = merged.get(config.category());
                if (existing != null) spawns.addAll(existing.spawns().unwrap());
                for (var spawn : config.spawns()) {
                    spawns.add(new MobSpawnSettings.SpawnerData(
                            spawn.type(), spawn.weight(), spawn.minCount(), spawn.maxCount()));
                }
                merged.put(config.category(), new StructureSpawnOverride(
                        config.boundingBox(), WeightedRandomList.create(spawns)));
            }
            access.isekai$setSettings(new Structure.StructureSettings(
                    settings.biomes(), merged, settings.step(), settings.terrainAdaptation()));
            IsekaiApi.LOGGER.debug("[Isekai] applied {} spawn override config(s) to {}",
                    configs.size(), ref.key().location());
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
                    IsekaiApi.LOGGER.warn("[Isekai] registry-ref check ({}): {}", dim.location(), entry);
                }
                totalMissing += missing.size();
            } catch (RuntimeException e) {
                IsekaiApi.LOGGER.error("[Isekai] registry-ref check ({}) aborted: {}",
                        dim.location(), e.toString());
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
                            ref.key().location(), (t == grounded ? "grounded_template" : "assembled"));
                    n[0]++;
                }
            });
            IsekaiApi.LOGGER.info("[Isekai] {} structure(s) using isekai_api types loaded in this world", n[0]);
        } catch (RuntimeException e) {
            IsekaiApi.LOGGER.warn("[Isekai] structure-presence check failed: {}", e.toString());
        }
    }
}
