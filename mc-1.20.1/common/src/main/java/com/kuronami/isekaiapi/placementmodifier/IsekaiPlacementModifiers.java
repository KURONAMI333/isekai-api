package com.kuronami.isekaiapi.placementmodifier;

import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

import java.util.function.Supplier;
import org.jetbrains.annotations.ApiStatus;

/**
 * Isekai's placement modifier types. Datapack consumers invoke these
 * via {@code "type": "isekai_api:<name>"} in their PlacedFeature JSON (the namespace is
 * the mod id, not the bare {@code "isekai"} prefix used by the in-house dispatch codecs
 * such as {@code SpatialPredicate}). The loader entry point registers the singleton
 * type instance behind each supplier.
 *
 * <p>Registered types:
 * <ul>
 *   <li>{@code isekai_api:surface_relative} — anchor to WORLD_SURFACE_WG + offset</li>
 *   <li>{@code isekai_api:fluid_relative} — anchor to water top/bottom + offset</li>
 *   <li>{@code isekai_api:in_block_context} — filter by surrounding block context</li>
 *   <li>{@code isekai_api:spatial_predicate} — filter by any {@link
 *       com.kuronami.isekaiapi.api.predicate.SpatialPredicate}</li>
 *   <li>{@code isekai_api:scatter} — jitter into N samples within a radius with optional
 *       minimum spacing (vanilla {@code count + in_square} plus non-overlap)</li>
 *   <li>{@code isekai_api:column_relative} — depth into the column's own terrain, for
 *       worldshapes whose altitude varies per column</li>
 *   <li>{@code isekai_api:dimension_guard} — place only in the declared dimension</li>
 *   <li>{@code isekai_api:biome_falloff} — thin out with horizontal distance from a biome</li>
 * </ul>
 */
@ApiStatus.Internal
public final class IsekaiPlacementModifiers {

    private static final PlacementModifierType<SurfaceRelativeModifier> SURFACE_RELATIVE_TYPE =
            () -> SurfaceRelativeModifier.CODEC.codec();
    private static final PlacementModifierType<FluidRelativeModifier> FLUID_RELATIVE_TYPE =
            () -> FluidRelativeModifier.CODEC.codec();
    private static final PlacementModifierType<InBlockContextModifier> IN_BLOCK_CONTEXT_TYPE =
            () -> InBlockContextModifier.CODEC.codec();
    private static final PlacementModifierType<SpatialPredicatePlacementModifier> SPATIAL_PREDICATE_TYPE =
            () -> SpatialPredicatePlacementModifier.CODEC.codec();
    private static final PlacementModifierType<ScatterPlacementModifier> SCATTER_TYPE =
            () -> ScatterPlacementModifier.CODEC.codec();
    private static final PlacementModifierType<FluidEdgeModifier> FLUID_EDGE_TYPE =
            () -> FluidEdgeModifier.CODEC.codec();
    private static final PlacementModifierType<SlopeFilterModifier> SLOPE_FILTER_TYPE =
            () -> SlopeFilterModifier.CODEC.codec();
    private static final PlacementModifierType<ColumnRelativeModifier> COLUMN_RELATIVE_TYPE =
            () -> ColumnRelativeModifier.CODEC.codec();
    private static final PlacementModifierType<DimensionGuardPlacementModifier> DIMENSION_GUARD_TYPE =
            () -> DimensionGuardPlacementModifier.CODEC.codec();
    private static final PlacementModifierType<BiomeFalloffModifier> BIOME_FALLOFF_TYPE =
            () -> BiomeFalloffModifier.CODEC.codec();

    public static final Supplier<PlacementModifierType<SurfaceRelativeModifier>> SURFACE_RELATIVE =
            () -> SURFACE_RELATIVE_TYPE;

    public static final Supplier<PlacementModifierType<FluidRelativeModifier>> FLUID_RELATIVE =
            () -> FLUID_RELATIVE_TYPE;

    public static final Supplier<PlacementModifierType<InBlockContextModifier>> IN_BLOCK_CONTEXT =
            () -> IN_BLOCK_CONTEXT_TYPE;

    public static final Supplier<PlacementModifierType<SpatialPredicatePlacementModifier>> SPATIAL_PREDICATE =
            () -> SPATIAL_PREDICATE_TYPE;

    public static final Supplier<PlacementModifierType<ScatterPlacementModifier>> SCATTER =
            () -> SCATTER_TYPE;

    public static final Supplier<PlacementModifierType<FluidEdgeModifier>> FLUID_EDGE =
            () -> FLUID_EDGE_TYPE;

    public static final Supplier<PlacementModifierType<SlopeFilterModifier>> SLOPE_FILTER =
            () -> SLOPE_FILTER_TYPE;

    public static final Supplier<PlacementModifierType<ColumnRelativeModifier>> COLUMN_RELATIVE =
            () -> COLUMN_RELATIVE_TYPE;

    public static final Supplier<PlacementModifierType<DimensionGuardPlacementModifier>> DIMENSION_GUARD =
            () -> DIMENSION_GUARD_TYPE;

    public static final Supplier<PlacementModifierType<BiomeFalloffModifier>> BIOME_FALLOFF =
            () -> BIOME_FALLOFF_TYPE;

    private IsekaiPlacementModifiers() {}
}
