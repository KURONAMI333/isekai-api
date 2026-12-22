package com.kuronami.isekaiapi.densityfunction;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;

import java.util.function.Supplier;
import org.jetbrains.annotations.ApiStatus;

/**
 * Neutral density function primitives. Each primitive is a small mathematical / geometric
 * operation; consumers compose them to express arbitrary worldshapes. The loader entry
 * point registers each supplier here into {@code BuiltInRegistries.DENSITY_FUNCTION_TYPE}
 * under the field's historical id.
 *
 * <p>Categories:
 * <ul>
 *   <li>Value sources: {@code constant}, {@code coordinate}</li>
 *   <li>Arithmetic: {@code add}, {@code multiply}, {@code negate}, {@code abs}</li>
 *   <li>Range: {@code clamp}</li>
 *   <li>Combinators: {@code min}, {@code max}, {@code lerp}, {@code step}</li>
 *   <li>Spatial reference: {@code distance}</li>
 *   <li>Coordinate transforms: {@code translate}, {@code scale_coord}, {@code repeat}</li>
 *   <li>Masks: {@code mask_y_range}</li>
 * </ul>
 *
 * <p>Vanilla density functions remain accessible via standard {@code minecraft:} keys —
 * Isekai does not re-export them.
 */
@ApiStatus.Internal
public final class IsekaiDensityFunctions {

    public static final Supplier<MapCodec<? extends DensityFunction>> CONSTANT =
            () -> ConstantDF.CODEC;
    public static final Supplier<MapCodec<? extends DensityFunction>> COORDINATE =
            () -> CoordinateDF.CODEC;
    public static final Supplier<MapCodec<? extends DensityFunction>> ADD =
            () -> AddDF.CODEC;
    public static final Supplier<MapCodec<? extends DensityFunction>> MULTIPLY =
            () -> MultiplyDF.CODEC;
    public static final Supplier<MapCodec<? extends DensityFunction>> NEGATE =
            () -> NegateDF.CODEC;
    public static final Supplier<MapCodec<? extends DensityFunction>> CLAMP =
            () -> ClampDF.CODEC;
    public static final Supplier<MapCodec<? extends DensityFunction>> ABS =
            () -> AbsDF.CODEC;
    public static final Supplier<MapCodec<? extends DensityFunction>> MIN =
            () -> MinDF.CODEC;
    public static final Supplier<MapCodec<? extends DensityFunction>> MAX =
            () -> MaxDF.CODEC;
    public static final Supplier<MapCodec<? extends DensityFunction>> LERP =
            () -> LerpDF.CODEC;
    public static final Supplier<MapCodec<? extends DensityFunction>> STEP =
            () -> StepDF.CODEC;
    public static final Supplier<MapCodec<? extends DensityFunction>> DISTANCE =
            () -> DistanceDF.CODEC;
    public static final Supplier<MapCodec<? extends DensityFunction>> TRANSLATE =
            () -> TranslateDF.CODEC;
    public static final Supplier<MapCodec<? extends DensityFunction>> SCALE_COORD =
            () -> ScaleCoordDF.CODEC;
    public static final Supplier<MapCodec<? extends DensityFunction>> REPEAT =
            () -> RepeatDF.CODEC;
    public static final Supplier<MapCodec<? extends DensityFunction>> MASK_Y_RANGE =
            () -> MaskYRangeDF.CODEC;

    // Neutral worldshape composers — theme-agnostic, combine with the primitives above.
    public static final Supplier<MapCodec<? extends DensityFunction>> SQUEEZE =
            () -> SqueezeDF.CODEC;
    public static final Supplier<MapCodec<? extends DensityFunction>> Y_ENVELOPE =
            () -> YEnvelopeDF.CODEC;
    public static final Supplier<MapCodec<? extends DensityFunction>> BLENDED_NOISE =
            () -> BlendedNoiseDF.CODEC;
    public static final Supplier<MapCodec<? extends DensityFunction>> BAND_DENSITY =
            () -> BandDensityDF.CODEC;

    // Neutral re-implementation of vanilla's package-private DensityFunctions.Mapped.QUARTER_NEGATIVE
    // (v -> v > 0 ? v : v*0.25). Same rationale as squeeze: vanilla's Mapped enum is unreachable
    // from outside, so the math is exposed here as a primitive. Pure value mapping, no terrain
    // semantics baked in.
    public static final Supplier<MapCodec<? extends DensityFunction>> QUARTER_NEGATIVE =
            () -> QuarterNegativeDF.CODEC;

    // Neutral terrain-density composer — assembles the proven non-terraced surface formula
    // from three structural inputs (depth_field, factor, base_noise). No themes baked in;
    // the consumer holds all theme vocabulary in their depth_field.
    public static final Supplier<MapCodec<? extends DensityFunction>> SLOPED_DENSITY =
            () -> SlopedDensityDF.CODEC;

    private IsekaiDensityFunctions() {}
}
