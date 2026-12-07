package com.kuronami.isekaiapi.placementmodifier;

import com.mojang.serialization.MapCodec;

import java.util.function.Supplier;
import org.jetbrains.annotations.ApiStatus;

/**
 * Isekai's placement modifier types. Datapack consumers invoke these
 * via {@code "type": "isekai_api:<name>"} in their PlacedFeature JSON (the namespace is
 * the mod id, not the bare {@code "isekai"} prefix used by the in-house dispatch codecs
 * such as {@code SpatialPredicate}). The loader entry point registers the MapCodec
 * behind each supplier.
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

    public static final Supplier<MapCodec<SurfaceRelativeModifier>> SURFACE_RELATIVE =
            () -> SurfaceRelativeModifier.CODEC;

    public static final Supplier<MapCodec<FluidRelativeModifier>> FLUID_RELATIVE =
            () -> FluidRelativeModifier.CODEC;

    public static final Supplier<MapCodec<InBlockContextModifier>> IN_BLOCK_CONTEXT =
            () -> InBlockContextModifier.CODEC;

    public static final Supplier<MapCodec<SpatialPredicatePlacementModifier>> SPATIAL_PREDICATE =
            () -> SpatialPredicatePlacementModifier.CODEC;

    public static final Supplier<MapCodec<ScatterPlacementModifier>> SCATTER =
            () -> ScatterPlacementModifier.CODEC;

    public static final Supplier<MapCodec<FluidEdgeModifier>> FLUID_EDGE =
            () -> FluidEdgeModifier.CODEC;

    public static final Supplier<MapCodec<SlopeFilterModifier>> SLOPE_FILTER =
            () -> SlopeFilterModifier.CODEC;

    public static final Supplier<MapCodec<ColumnRelativeModifier>> COLUMN_RELATIVE =
            () -> ColumnRelativeModifier.CODEC;

    public static final Supplier<MapCodec<DimensionGuardPlacementModifier>> DIMENSION_GUARD =
            () -> DimensionGuardPlacementModifier.CODEC;

    public static final Supplier<MapCodec<BiomeFalloffModifier>> BIOME_FALLOFF =
            () -> BiomeFalloffModifier.CODEC;

    private IsekaiPlacementModifiers() {}
}
