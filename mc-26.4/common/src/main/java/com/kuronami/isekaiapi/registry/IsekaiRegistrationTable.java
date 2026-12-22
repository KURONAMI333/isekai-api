package com.kuronami.isekaiapi.registry;

import com.kuronami.isekaiapi.api.biomesource.BiomeZone;
import com.kuronami.isekaiapi.api.predicate.SpatialPredicate;
import com.kuronami.isekaiapi.api.registry.IsekaiRegistries;
import com.kuronami.isekaiapi.api.remap.RemapStrategy;
import com.kuronami.isekaiapi.api.remap.SurfaceAnchor;
import com.kuronami.isekaiapi.api.remap.TransitionRule;
import com.kuronami.isekaiapi.biomesource.IsekaiBiomeSources;
import com.kuronami.isekaiapi.densityfunction.IsekaiDensityFunctions;
import com.kuronami.isekaiapi.feature.ClusterFeature;
import com.kuronami.isekaiapi.feature.PoolFeature;
import com.kuronami.isekaiapi.placementmodifier.IsekaiPlacementModifiers;
import com.kuronami.isekaiapi.structure.IsekaiStructures;
import com.kuronami.isekaiapi.surfacerule.IsekaiSurfaceRules;
import com.kuronami.isekaiapi.tree.IsekaiTreePlacers;
import com.kuronami.isekaiapi.tree.decorators.IsekaiTreeDecorators;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import org.jetbrains.annotations.ApiStatus;

import java.util.function.Supplier;

/**
 * The single source of truth for every registry id Isekai owns: the five SPI
 * {@code MapCodec} registries plus the vanilla-extension registries (density
 * functions, placement modifiers, surface rules, biome sources, tree placers and
 * decorators, features, structures). Each loader's registration bridge walks this
 * table through a {@link Registrar} adapter — NeoForge feeds the suppliers into
 * {@code DeferredRegister}s, Fabric registers them directly — so the id list and
 * its order exist in exactly one place and cannot drift between loaders.
 *
 * <p>Emission order is the historical NeoForge registration order; the adapters
 * preserve it (NeoForge additionally interleaves its loader-only biome/structure
 * modifier registries at their original positions).
 * @since 3.1.0
 */
@ApiStatus.Internal
public final class IsekaiRegistrationTable {

    private IsekaiRegistrationTable() {}

    /** Loader-side sink for one table entry. */
    public interface Registrar {

        /**
         * Register {@code value} under {@code id} (path only; the {@code isekai_api}
         * namespace is implied) in the registry named by {@code registry}. The
         * registry key is intentionally not tied to {@code T}: vanilla registry
         * keys carry wildcard element types ({@code Registry<StructureType<?>>})
         * while the holders supply concrete ones ({@code StructureType<X>}).
         */
        <T> void register(ResourceKey<? extends Registry<?>> registry, String id, Supplier<T> value);
    }

    /** Emit every registration in historical order through {@code registrar}. */
    public static void registerAll(Registrar registrar) {
        // --- SPI registries -------------------------------------------------
        registrar.register(IsekaiRegistries.SPATIAL_PREDICATE_TYPE, "y_in_range",    () -> SpatialPredicate.YInRange.MAP_CODEC);
        registrar.register(IsekaiRegistries.SPATIAL_PREDICATE_TYPE, "solid_floor",   () -> SpatialPredicate.SolidFloor.MAP_CODEC);
        registrar.register(IsekaiRegistries.SPATIAL_PREDICATE_TYPE, "solid_ceiling", () -> SpatialPredicate.SolidCeiling.MAP_CODEC);
        registrar.register(IsekaiRegistries.SPATIAL_PREDICATE_TYPE, "terrain_slope", () -> SpatialPredicate.TerrainSlope.MAP_CODEC);
        registrar.register(IsekaiRegistries.SPATIAL_PREDICATE_TYPE, "near_block",    () -> SpatialPredicate.NearBlock.MAP_CODEC);
        registrar.register(IsekaiRegistries.SPATIAL_PREDICATE_TYPE, "near_biome",    () -> SpatialPredicate.NearBiome.MAP_CODEC);
        registrar.register(IsekaiRegistries.SPATIAL_PREDICATE_TYPE, "in_fluid",      () -> SpatialPredicate.InFluid.MAP_CODEC);
        registrar.register(IsekaiRegistries.SPATIAL_PREDICATE_TYPE, "always",        () -> SpatialPredicate.Always.MAP_CODEC);
        registrar.register(IsekaiRegistries.SPATIAL_PREDICATE_TYPE, "never",         () -> SpatialPredicate.Never.MAP_CODEC);
        registrar.register(IsekaiRegistries.SPATIAL_PREDICATE_TYPE, "and",           () -> SpatialPredicate.And.MAP_CODEC);
        registrar.register(IsekaiRegistries.SPATIAL_PREDICATE_TYPE, "or",            () -> SpatialPredicate.Or.MAP_CODEC);
        registrar.register(IsekaiRegistries.SPATIAL_PREDICATE_TYPE, "not",           () -> SpatialPredicate.Not.MAP_CODEC);

        registrar.register(IsekaiRegistries.REMAP_STRATEGY_TYPE, "linear",      () -> RemapStrategy.Linear.MAP_CODEC);
        registrar.register(IsekaiRegistries.REMAP_STRATEGY_TYPE, "band_split",  () -> RemapStrategy.BandSplit.MAP_CODEC);
        registrar.register(IsekaiRegistries.REMAP_STRATEGY_TYPE, "fixed_range", () -> RemapStrategy.FixedRange.MAP_CODEC);
        registrar.register(IsekaiRegistries.REMAP_STRATEGY_TYPE, "inverted",    () -> RemapStrategy.Inverted.MAP_CODEC);
        registrar.register(IsekaiRegistries.REMAP_STRATEGY_TYPE, "count_scale", () -> RemapStrategy.CountScale.MAP_CODEC);
        registrar.register(IsekaiRegistries.REMAP_STRATEGY_TYPE, "column_local",() -> RemapStrategy.ColumnLocal.MAP_CODEC);
        registrar.register(IsekaiRegistries.REMAP_STRATEGY_TYPE, "identity",    () -> RemapStrategy.Identity.MAP_CODEC);
        registrar.register(IsekaiRegistries.REMAP_STRATEGY_TYPE, "pipe",        () -> RemapStrategy.Pipe.MAP_CODEC);

        registrar.register(IsekaiRegistries.BIOME_ZONE_TYPE, "always",          () -> BiomeZone.Always.MAP_CODEC);
        registrar.register(IsekaiRegistries.BIOME_ZONE_TYPE, "y_above",         () -> BiomeZone.YAbove.MAP_CODEC);
        registrar.register(IsekaiRegistries.BIOME_ZONE_TYPE, "y_below",         () -> BiomeZone.YBelow.MAP_CODEC);
        registrar.register(IsekaiRegistries.BIOME_ZONE_TYPE, "y_between",       () -> BiomeZone.YBetween.MAP_CODEC);
        registrar.register(IsekaiRegistries.BIOME_ZONE_TYPE, "within_distance", () -> BiomeZone.WithinDistance.MAP_CODEC);
        registrar.register(IsekaiRegistries.BIOME_ZONE_TYPE, "beyond_distance", () -> BiomeZone.BeyondDistance.MAP_CODEC);
        registrar.register(IsekaiRegistries.BIOME_ZONE_TYPE, "box",             () -> BiomeZone.Box.MAP_CODEC);
        registrar.register(IsekaiRegistries.BIOME_ZONE_TYPE, "chunk_box",       () -> BiomeZone.ChunkBox.MAP_CODEC);
        registrar.register(IsekaiRegistries.BIOME_ZONE_TYPE, "and",             () -> BiomeZone.And.MAP_CODEC);
        registrar.register(IsekaiRegistries.BIOME_ZONE_TYPE, "or",              () -> BiomeZone.Or.MAP_CODEC);
        registrar.register(IsekaiRegistries.BIOME_ZONE_TYPE, "not",             () -> BiomeZone.Not.MAP_CODEC);
        registrar.register(IsekaiRegistries.BIOME_ZONE_TYPE, "noise_threshold", () -> BiomeZone.NoiseThreshold.MAP_CODEC);
        registrar.register(IsekaiRegistries.BIOME_ZONE_TYPE, "edge_jitter",     () -> BiomeZone.EdgeJitter.MAP_CODEC);
        registrar.register(IsekaiRegistries.BIOME_ZONE_TYPE, "base_biome",      () -> BiomeZone.BaseBiome.MAP_CODEC);
        registrar.register(IsekaiRegistries.BIOME_ZONE_TYPE, "climate",         () -> BiomeZone.ClimateMatch.MAP_CODEC);

        registrar.register(IsekaiRegistries.SURFACE_ANCHOR_TYPE, "world_surface", () -> SurfaceAnchor.WorldSurface.MAP_CODEC);
        registrar.register(IsekaiRegistries.SURFACE_ANCHOR_TYPE, "below_fluid",   () -> SurfaceAnchor.BelowFluid.MAP_CODEC);
        registrar.register(IsekaiRegistries.SURFACE_ANCHOR_TYPE, "fixed_y",       () -> SurfaceAnchor.FixedY.MAP_CODEC);
        registrar.register(IsekaiRegistries.SURFACE_ANCHOR_TYPE, "world_floor",   () -> SurfaceAnchor.WorldFloor.MAP_CODEC);

        registrar.register(IsekaiRegistries.TRANSITION_RULE_TYPE, "hard",  () -> TransitionRule.Hard.MAP_CODEC);
        registrar.register(IsekaiRegistries.TRANSITION_RULE_TYPE, "blend", () -> TransitionRule.Blend.MAP_CODEC);
        registrar.register(IsekaiRegistries.TRANSITION_RULE_TYPE, "gap",   () -> TransitionRule.Gap.MAP_CODEC);

        // --- Vanilla-extension registries -----------------------------------
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "constant", IsekaiDensityFunctions.CONSTANT);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "coordinate", IsekaiDensityFunctions.COORDINATE);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "add", IsekaiDensityFunctions.ADD);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "multiply", IsekaiDensityFunctions.MULTIPLY);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "negate", IsekaiDensityFunctions.NEGATE);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "clamp", IsekaiDensityFunctions.CLAMP);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "abs", IsekaiDensityFunctions.ABS);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "min", IsekaiDensityFunctions.MIN);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "max", IsekaiDensityFunctions.MAX);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "lerp", IsekaiDensityFunctions.LERP);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "step", IsekaiDensityFunctions.STEP);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "distance", IsekaiDensityFunctions.DISTANCE);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "translate", IsekaiDensityFunctions.TRANSLATE);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "scale_coord", IsekaiDensityFunctions.SCALE_COORD);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "repeat", IsekaiDensityFunctions.REPEAT);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "mask_y_range", IsekaiDensityFunctions.MASK_Y_RANGE);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "squeeze", IsekaiDensityFunctions.SQUEEZE);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "y_envelope", IsekaiDensityFunctions.Y_ENVELOPE);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "blended_noise", IsekaiDensityFunctions.BLENDED_NOISE);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "band_density", IsekaiDensityFunctions.BAND_DENSITY);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "quarter_negative", IsekaiDensityFunctions.QUARTER_NEGATIVE);
        registrar.register(Registries.DENSITY_FUNCTION_TYPE, "sloped_density", IsekaiDensityFunctions.SLOPED_DENSITY);

        registrar.register(Registries.PLACEMENT_MODIFIER_TYPE, "surface_relative", IsekaiPlacementModifiers.SURFACE_RELATIVE);
        registrar.register(Registries.PLACEMENT_MODIFIER_TYPE, "fluid_relative", IsekaiPlacementModifiers.FLUID_RELATIVE);
        registrar.register(Registries.PLACEMENT_MODIFIER_TYPE, "in_block_context", IsekaiPlacementModifiers.IN_BLOCK_CONTEXT);
        registrar.register(Registries.PLACEMENT_MODIFIER_TYPE, "spatial_predicate", IsekaiPlacementModifiers.SPATIAL_PREDICATE);
        registrar.register(Registries.PLACEMENT_MODIFIER_TYPE, "scatter", IsekaiPlacementModifiers.SCATTER);
        registrar.register(Registries.PLACEMENT_MODIFIER_TYPE, "fluid_edge", IsekaiPlacementModifiers.FLUID_EDGE);
        registrar.register(Registries.PLACEMENT_MODIFIER_TYPE, "slope_filter", IsekaiPlacementModifiers.SLOPE_FILTER);
        registrar.register(Registries.PLACEMENT_MODIFIER_TYPE, "column_relative", IsekaiPlacementModifiers.COLUMN_RELATIVE);
        registrar.register(Registries.PLACEMENT_MODIFIER_TYPE, "dimension_guard", IsekaiPlacementModifiers.DIMENSION_GUARD);
        registrar.register(Registries.PLACEMENT_MODIFIER_TYPE, "biome_falloff", IsekaiPlacementModifiers.BIOME_FALLOFF);

        registrar.register(Registries.MATERIAL_RULE, "worldshape_surface_top", IsekaiSurfaceRules.WORLDSHAPE_SURFACE_TOP);
        registrar.register(Registries.MATERIAL_RULE, "worldshape_default_block", IsekaiSurfaceRules.WORLDSHAPE_DEFAULT_BLOCK);
        registrar.register(Registries.MATERIAL_RULE, "strata", IsekaiSurfaceRules.STRATA);
        registrar.register(Registries.MATERIAL_RULE, "vanilla_overworld_surface", IsekaiSurfaceRules.VANILLA_OVERWORLD_SURFACE);
        registrar.register(Registries.MATERIAL_RULE, "vanilla_nether_surface", IsekaiSurfaceRules.VANILLA_NETHER_SURFACE);

        registrar.register(Registries.BIOME_SOURCE, "rule", IsekaiBiomeSources.RULE);
        registrar.register(Registries.BIOME_SOURCE, "climate_zones", IsekaiBiomeSources.CLIMATE_ZONES);
        registrar.register(Registries.BIOME_SOURCE, "override", IsekaiBiomeSources.OVERRIDE);
        registrar.register(Registries.BIOME_SOURCE, "coexistence", IsekaiBiomeSources.COEXISTENCE);

        registrar.register(Registries.TRUNK_PLACER_TYPE, "leaning", IsekaiTreePlacers.LEANING);
        registrar.register(Registries.TRUNK_PLACER_TYPE, "curved", IsekaiTreePlacers.CURVED);
        registrar.register(Registries.TRUNK_PLACER_TYPE, "branching", IsekaiTreePlacers.BRANCHING);
        registrar.register(Registries.FOLIAGE_PLACER_TYPE, "sphere", IsekaiTreePlacers.SPHERE);
        registrar.register(Registries.FOLIAGE_PLACER_TYPE, "frond", IsekaiTreePlacers.FROND);
        registrar.register(Registries.FOLIAGE_PLACER_TYPE, "fan", IsekaiTreePlacers.FAN);
        registrar.register(Registries.FOLIAGE_PLACER_TYPE, "cone", IsekaiTreePlacers.CONE);
        registrar.register(Registries.FOLIAGE_PLACER_TYPE, "disc", IsekaiTreePlacers.DISC);
        registrar.register(Registries.FOLIAGE_PLACER_TYPE, "weeping", IsekaiTreePlacers.WEEPING);
        registrar.register(Registries.FOLIAGE_PLACER_TYPE, "none", IsekaiTreePlacers.NONE);

        registrar.register(Registries.TREE_DECORATOR_TYPE, "attach_to_logs", IsekaiTreeDecorators.ATTACH_TO_LOGS);
        registrar.register(Registries.TREE_DECORATOR_TYPE, "ground_patch", IsekaiTreeDecorators.GROUND_PATCH);
        registrar.register(Registries.TREE_DECORATOR_TYPE, "hang_from_leaves", IsekaiTreeDecorators.HANG_FROM_LEAVES);
        registrar.register(Registries.TREE_DECORATOR_TYPE, "snow_cap", IsekaiTreeDecorators.SNOW_CAP);
        registrar.register(Registries.TREE_DECORATOR_TYPE, "branch_stubs", IsekaiTreeDecorators.BRANCH_STUBS);
        registrar.register(Registries.TREE_DECORATOR_TYPE, "broken_top", IsekaiTreeDecorators.BROKEN_TOP);

        registrar.register(Registries.FEATURE, "cluster", () -> ClusterFeature.CODEC);
        registrar.register(Registries.FEATURE, "pool", () -> PoolFeature.CODEC);

        registrar.register(Registries.STRUCTURE_TYPE, "assembled", IsekaiStructures.ASSEMBLED);
        registrar.register(Registries.STRUCTURE_PIECE, "assembled_piece", IsekaiStructures.ASSEMBLED_PIECE);
        registrar.register(Registries.STRUCTURE_TYPE, "grounded_template", IsekaiStructures.GROUNDED_TEMPLATE);
        registrar.register(Registries.STRUCTURE_PIECE, "grounded_template_piece", IsekaiStructures.GROUNDED_TEMPLATE_PIECE);
        registrar.register(Registries.STRUCTURE_PROCESSOR, "leaf_distances", IsekaiStructures.LEAF_DISTANCES);
    }
}
