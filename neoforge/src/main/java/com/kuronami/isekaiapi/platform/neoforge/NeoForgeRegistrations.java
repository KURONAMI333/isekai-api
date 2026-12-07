package com.kuronami.isekaiapi.platform.neoforge;

import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.biomesource.BiomeZone;
import com.kuronami.isekaiapi.api.predicate.SpatialPredicate;
import com.kuronami.isekaiapi.api.registry.IsekaiRegistries;
import com.kuronami.isekaiapi.api.remap.RemapStrategy;
import com.kuronami.isekaiapi.api.remap.SurfaceAnchor;
import com.kuronami.isekaiapi.api.remap.TransitionRule;
import com.kuronami.isekaiapi.biomemodifier.IsekaiBiomeModifiers;
import com.kuronami.isekaiapi.biomesource.IsekaiBiomeSources;
import com.kuronami.isekaiapi.densityfunction.IsekaiDensityFunctions;
import com.kuronami.isekaiapi.feature.IsekaiFeatures;
import com.kuronami.isekaiapi.placementmodifier.IsekaiPlacementModifiers;
import com.kuronami.isekaiapi.registry.IsekaiSpiTypes;
import com.kuronami.isekaiapi.structure.IsekaiStructures;
import com.kuronami.isekaiapi.structuremodifier.IsekaiStructureModifiers;
import com.kuronami.isekaiapi.surfacerule.IsekaiSurfaceRules;
import com.kuronami.isekaiapi.tree.IsekaiTreePlacers;
import com.kuronami.isekaiapi.tree.decorators.IsekaiTreeDecorators;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.ApiStatus;

/**
 * NeoForge registration bridge: creates the {@code DeferredRegister}s for every
 * loader-neutral holder in {@code common} and populates the five SPI registries.
 * Registration ids and order match the pre-split single-project build exactly.
 */
@ApiStatus.Internal
public final class NeoForgeRegistrations {

    private NeoForgeRegistrations() {}

    public static void register(IEventBus modBus) {
        registerSpiTypes(modBus);
        registerDensityFunctions(modBus);
        registerPlacementModifiers(modBus);
        IsekaiBiomeModifiers.register(modBus);
        IsekaiStructureModifiers.register(modBus);
        registerSurfaceRules(modBus);
        registerBiomeSources(modBus);
        registerTreePlacers(modBus);
        registerTreeDecorators(modBus);
        registerFeatures(modBus);
        registerStructures(modBus);
    }

    private static void registerSpiTypes(IEventBus modBus) {
        var spatialPredicateTypes = DeferredRegister.create(
                IsekaiRegistries.SPATIAL_PREDICATE_TYPE, IsekaiApi.MODID);
        spatialPredicateTypes.register("y_in_range",    () -> SpatialPredicate.YInRange.MAP_CODEC);
        spatialPredicateTypes.register("solid_floor",   () -> SpatialPredicate.SolidFloor.MAP_CODEC);
        spatialPredicateTypes.register("solid_ceiling", () -> SpatialPredicate.SolidCeiling.MAP_CODEC);
        spatialPredicateTypes.register("terrain_slope", () -> SpatialPredicate.TerrainSlope.MAP_CODEC);
        spatialPredicateTypes.register("near_block",    () -> SpatialPredicate.NearBlock.MAP_CODEC);
        spatialPredicateTypes.register("near_biome",    () -> SpatialPredicate.NearBiome.MAP_CODEC);
        spatialPredicateTypes.register("in_fluid",      () -> SpatialPredicate.InFluid.MAP_CODEC);
        spatialPredicateTypes.register("always",        () -> SpatialPredicate.Always.MAP_CODEC);
        spatialPredicateTypes.register("never",         () -> SpatialPredicate.Never.MAP_CODEC);
        spatialPredicateTypes.register("and",           () -> SpatialPredicate.And.MAP_CODEC);
        spatialPredicateTypes.register("or",            () -> SpatialPredicate.Or.MAP_CODEC);
        spatialPredicateTypes.register("not",           () -> SpatialPredicate.Not.MAP_CODEC);
        IsekaiSpiTypes.installSpatialPredicateRegistry(spatialPredicateTypes.getRegistry());
        spatialPredicateTypes.makeRegistry(b -> b.sync(false));
        spatialPredicateTypes.register(modBus);

        var remapStrategyTypes = DeferredRegister.create(
                IsekaiRegistries.REMAP_STRATEGY_TYPE, IsekaiApi.MODID);
        remapStrategyTypes.register("linear",      () -> RemapStrategy.Linear.MAP_CODEC);
        remapStrategyTypes.register("band_split",  () -> RemapStrategy.BandSplit.MAP_CODEC);
        remapStrategyTypes.register("fixed_range", () -> RemapStrategy.FixedRange.MAP_CODEC);
        remapStrategyTypes.register("inverted",    () -> RemapStrategy.Inverted.MAP_CODEC);
        remapStrategyTypes.register("count_scale", () -> RemapStrategy.CountScale.MAP_CODEC);
        remapStrategyTypes.register("column_local",() -> RemapStrategy.ColumnLocal.MAP_CODEC);
        remapStrategyTypes.register("identity",    () -> RemapStrategy.Identity.MAP_CODEC);
        remapStrategyTypes.register("pipe",        () -> RemapStrategy.Pipe.MAP_CODEC);
        IsekaiSpiTypes.installRemapStrategyRegistry(remapStrategyTypes.getRegistry());
        remapStrategyTypes.makeRegistry(b -> b.sync(false));
        remapStrategyTypes.register(modBus);

        var biomeZoneTypes = DeferredRegister.create(
                IsekaiRegistries.BIOME_ZONE_TYPE, IsekaiApi.MODID);
        biomeZoneTypes.register("always",          () -> BiomeZone.Always.MAP_CODEC);
        biomeZoneTypes.register("y_above",         () -> BiomeZone.YAbove.MAP_CODEC);
        biomeZoneTypes.register("y_below",         () -> BiomeZone.YBelow.MAP_CODEC);
        biomeZoneTypes.register("y_between",       () -> BiomeZone.YBetween.MAP_CODEC);
        biomeZoneTypes.register("within_distance", () -> BiomeZone.WithinDistance.MAP_CODEC);
        biomeZoneTypes.register("beyond_distance", () -> BiomeZone.BeyondDistance.MAP_CODEC);
        biomeZoneTypes.register("box",             () -> BiomeZone.Box.MAP_CODEC);
        biomeZoneTypes.register("chunk_box",       () -> BiomeZone.ChunkBox.MAP_CODEC);
        biomeZoneTypes.register("and",             () -> BiomeZone.And.MAP_CODEC);
        biomeZoneTypes.register("or",              () -> BiomeZone.Or.MAP_CODEC);
        biomeZoneTypes.register("not",             () -> BiomeZone.Not.MAP_CODEC);
        biomeZoneTypes.register("noise_threshold", () -> BiomeZone.NoiseThreshold.MAP_CODEC);
        biomeZoneTypes.register("edge_jitter",     () -> BiomeZone.EdgeJitter.MAP_CODEC);
        biomeZoneTypes.register("base_biome",      () -> BiomeZone.BaseBiome.MAP_CODEC);
        biomeZoneTypes.register("climate",         () -> BiomeZone.ClimateMatch.MAP_CODEC);
        IsekaiSpiTypes.installBiomeZoneRegistry(biomeZoneTypes.getRegistry());
        biomeZoneTypes.makeRegistry(b -> b.sync(false));
        biomeZoneTypes.register(modBus);

        var surfaceAnchorTypes = DeferredRegister.create(
                IsekaiRegistries.SURFACE_ANCHOR_TYPE, IsekaiApi.MODID);
        surfaceAnchorTypes.register("world_surface", () -> SurfaceAnchor.WorldSurface.MAP_CODEC);
        surfaceAnchorTypes.register("below_fluid",   () -> SurfaceAnchor.BelowFluid.MAP_CODEC);
        surfaceAnchorTypes.register("fixed_y",       () -> SurfaceAnchor.FixedY.MAP_CODEC);
        surfaceAnchorTypes.register("world_floor",   () -> SurfaceAnchor.WorldFloor.MAP_CODEC);
        IsekaiSpiTypes.installSurfaceAnchorRegistry(surfaceAnchorTypes.getRegistry());
        surfaceAnchorTypes.makeRegistry(b -> b.sync(false));
        surfaceAnchorTypes.register(modBus);

        var transitionRuleTypes = DeferredRegister.create(
                IsekaiRegistries.TRANSITION_RULE_TYPE, IsekaiApi.MODID);
        transitionRuleTypes.register("hard",  () -> TransitionRule.Hard.MAP_CODEC);
        transitionRuleTypes.register("blend", () -> TransitionRule.Blend.MAP_CODEC);
        transitionRuleTypes.register("gap",   () -> TransitionRule.Gap.MAP_CODEC);
        IsekaiSpiTypes.installTransitionRuleRegistry(transitionRuleTypes.getRegistry());
        transitionRuleTypes.makeRegistry(b -> b.sync(false));
        transitionRuleTypes.register(modBus);

        IsekaiApi.LOGGER.info("[Isekai] SPI type registries created (spatial_predicate, remap_strategy, "
                + "biome_zone, surface_anchor, transition_rule)");
    }

    private static void registerDensityFunctions(IEventBus modBus) {
        var codecs = DeferredRegister.create(BuiltInRegistries.DENSITY_FUNCTION_TYPE, IsekaiApi.MODID);
        codecs.register("constant", IsekaiDensityFunctions.CONSTANT);
        codecs.register("coordinate", IsekaiDensityFunctions.COORDINATE);
        codecs.register("add", IsekaiDensityFunctions.ADD);
        codecs.register("multiply", IsekaiDensityFunctions.MULTIPLY);
        codecs.register("negate", IsekaiDensityFunctions.NEGATE);
        codecs.register("clamp", IsekaiDensityFunctions.CLAMP);
        codecs.register("abs", IsekaiDensityFunctions.ABS);
        codecs.register("min", IsekaiDensityFunctions.MIN);
        codecs.register("max", IsekaiDensityFunctions.MAX);
        codecs.register("lerp", IsekaiDensityFunctions.LERP);
        codecs.register("step", IsekaiDensityFunctions.STEP);
        codecs.register("distance", IsekaiDensityFunctions.DISTANCE);
        codecs.register("translate", IsekaiDensityFunctions.TRANSLATE);
        codecs.register("scale_coord", IsekaiDensityFunctions.SCALE_COORD);
        codecs.register("repeat", IsekaiDensityFunctions.REPEAT);
        codecs.register("mask_y_range", IsekaiDensityFunctions.MASK_Y_RANGE);
        codecs.register("squeeze", IsekaiDensityFunctions.SQUEEZE);
        codecs.register("y_envelope", IsekaiDensityFunctions.Y_ENVELOPE);
        codecs.register("blended_noise", IsekaiDensityFunctions.BLENDED_NOISE);
        codecs.register("band_density", IsekaiDensityFunctions.BAND_DENSITY);
        codecs.register("quarter_negative", IsekaiDensityFunctions.QUARTER_NEGATIVE);
        codecs.register("sloped_density", IsekaiDensityFunctions.SLOPED_DENSITY);
        codecs.register(modBus);
        IsekaiApi.LOGGER.info("[Isekai] density function types registered: 16 primitives + 6 composers (squeeze, y_envelope, blended_noise, band_density, quarter_negative, sloped_density)");
    }

    private static void registerPlacementModifiers(IEventBus modBus) {
        var types = DeferredRegister.create(BuiltInRegistries.PLACEMENT_MODIFIER_TYPE, IsekaiApi.MODID);
        types.register("surface_relative", IsekaiPlacementModifiers.SURFACE_RELATIVE);
        types.register("fluid_relative", IsekaiPlacementModifiers.FLUID_RELATIVE);
        types.register("in_block_context", IsekaiPlacementModifiers.IN_BLOCK_CONTEXT);
        types.register("spatial_predicate", IsekaiPlacementModifiers.SPATIAL_PREDICATE);
        types.register("scatter", IsekaiPlacementModifiers.SCATTER);
        types.register("fluid_edge", IsekaiPlacementModifiers.FLUID_EDGE);
        types.register("slope_filter", IsekaiPlacementModifiers.SLOPE_FILTER);
        types.register("column_relative", IsekaiPlacementModifiers.COLUMN_RELATIVE);
        types.register("dimension_guard", IsekaiPlacementModifiers.DIMENSION_GUARD);
        types.register("biome_falloff", IsekaiPlacementModifiers.BIOME_FALLOFF);
        types.register(modBus);
        IsekaiApi.LOGGER.info("[Isekai] placement modifiers registered: surface_relative, fluid_relative, in_block_context, spatial_predicate, scatter, fluid_edge, slope_filter, column_relative, dimension_guard, biome_falloff");
    }

    private static void registerSurfaceRules(IEventBus modBus) {
        var codecs = DeferredRegister.create(BuiltInRegistries.MATERIAL_RULE, IsekaiApi.MODID);
        codecs.register("worldshape_surface_top", IsekaiSurfaceRules.WORLDSHAPE_SURFACE_TOP);
        codecs.register("worldshape_default_block", IsekaiSurfaceRules.WORLDSHAPE_DEFAULT_BLOCK);
        codecs.register("strata", IsekaiSurfaceRules.STRATA);
        codecs.register("vanilla_overworld_surface", IsekaiSurfaceRules.VANILLA_OVERWORLD_SURFACE);
        codecs.register("vanilla_nether_surface", IsekaiSurfaceRules.VANILLA_NETHER_SURFACE);
        codecs.register(modBus);
        IsekaiApi.LOGGER.info("[Isekai] surface rule sources registered: worldshape_surface_top, worldshape_default_block, strata, vanilla_overworld_surface, vanilla_nether_surface");
    }

    private static void registerBiomeSources(IEventBus modBus) {
        var codecs = DeferredRegister.create(BuiltInRegistries.BIOME_SOURCE, IsekaiApi.MODID);
        codecs.register("rule", IsekaiBiomeSources.RULE);
        codecs.register("climate_zones", IsekaiBiomeSources.CLIMATE_ZONES);
        codecs.register("override", IsekaiBiomeSources.OVERRIDE);
        codecs.register(modBus);
        IsekaiApi.LOGGER.info("[Isekai] biome sources registered: rule, climate_zones, override");
    }

    private static void registerTreePlacers(IEventBus modBus) {
        var trunkPlacers = DeferredRegister.create(BuiltInRegistries.TRUNK_PLACER_TYPE, IsekaiApi.MODID);
        trunkPlacers.register("leaning", IsekaiTreePlacers.LEANING);
        trunkPlacers.register("curved", IsekaiTreePlacers.CURVED);
        trunkPlacers.register("branching", IsekaiTreePlacers.BRANCHING);
        trunkPlacers.register(modBus);

        var foliagePlacers = DeferredRegister.create(BuiltInRegistries.FOLIAGE_PLACER_TYPE, IsekaiApi.MODID);
        foliagePlacers.register("sphere", IsekaiTreePlacers.SPHERE);
        foliagePlacers.register("frond", IsekaiTreePlacers.FROND);
        foliagePlacers.register("fan", IsekaiTreePlacers.FAN);
        foliagePlacers.register("cone", IsekaiTreePlacers.CONE);
        foliagePlacers.register("disc", IsekaiTreePlacers.DISC);
        foliagePlacers.register("weeping", IsekaiTreePlacers.WEEPING);
        foliagePlacers.register("none", IsekaiTreePlacers.NONE);
        foliagePlacers.register(modBus);

        IsekaiApi.LOGGER.info("[Isekai] tree placers registered: leaning, curved, branching (trunk); sphere, frond, fan, cone, disc, weeping, none (foliage)");
    }

    private static void registerTreeDecorators(IEventBus modBus) {
        var decorators = DeferredRegister.create(BuiltInRegistries.TREE_DECORATOR_TYPE, IsekaiApi.MODID);
        decorators.register("attach_to_logs", IsekaiTreeDecorators.ATTACH_TO_LOGS);
        decorators.register("ground_patch", IsekaiTreeDecorators.GROUND_PATCH);
        decorators.register("hang_from_leaves", IsekaiTreeDecorators.HANG_FROM_LEAVES);
        decorators.register("snow_cap", IsekaiTreeDecorators.SNOW_CAP);
        decorators.register("branch_stubs", IsekaiTreeDecorators.BRANCH_STUBS);
        decorators.register("broken_top", IsekaiTreeDecorators.BROKEN_TOP);
        decorators.register(modBus);
        IsekaiApi.LOGGER.info("[Isekai] tree decorators registered: attach_to_logs, ground_patch, "
                + "hang_from_leaves, snow_cap, branch_stubs, broken_top");
    }

    private static void registerFeatures(IEventBus modBus) {
        var features = DeferredRegister.create(BuiltInRegistries.FEATURE, IsekaiApi.MODID);
        features.register("cluster", IsekaiFeatures.CLUSTER);
        features.register("pool", IsekaiFeatures.POOL);
        features.register(modBus);
        IsekaiApi.LOGGER.info("[Isekai] features registered: cluster, pool");
    }

    private static void registerStructures(IEventBus modBus) {
        var structureTypes = DeferredRegister.create(BuiltInRegistries.STRUCTURE_TYPE, IsekaiApi.MODID);
        var structurePieceTypes = DeferredRegister.create(BuiltInRegistries.STRUCTURE_PIECE, IsekaiApi.MODID);
        var structureProcessors = DeferredRegister.create(BuiltInRegistries.STRUCTURE_PROCESSOR, IsekaiApi.MODID);

        structureTypes.register("assembled", IsekaiStructures.ASSEMBLED);
        structurePieceTypes.register("assembled_piece", IsekaiStructures.ASSEMBLED_PIECE);
        structureTypes.register("grounded_template", IsekaiStructures.GROUNDED_TEMPLATE);
        structurePieceTypes.register("grounded_template_piece", IsekaiStructures.GROUNDED_TEMPLATE_PIECE);
        structureProcessors.register("leaf_distances", IsekaiStructures.LEAF_DISTANCES);

        structureTypes.register(modBus);
        structurePieceTypes.register(modBus);
        structureProcessors.register(modBus);
        IsekaiApi.LOGGER.info("[Isekai] structures registered: assembled, grounded_template (types) + pieces; leaf_distances (processor)");
    }
}
