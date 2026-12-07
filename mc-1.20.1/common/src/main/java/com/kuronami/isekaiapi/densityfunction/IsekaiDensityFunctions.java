package com.kuronami.isekaiapi.densityfunction;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.Codec;
import net.minecraft.world.level.levelgen.DensityFunction;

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

    public static final Supplier<Codec<? extends DensityFunction>> CONSTANT =
            () -> ConstantDF.KEY_CODEC.codec();
    public static final Supplier<Codec<? extends DensityFunction>> COORDINATE =
            () -> CoordinateDF.KEY_CODEC.codec();
    public static final Supplier<Codec<? extends DensityFunction>> ADD =
            () -> AddDF.KEY_CODEC.codec();
    public static final Supplier<Codec<? extends DensityFunction>> MULTIPLY =
            () -> MultiplyDF.KEY_CODEC.codec();
    public static final Supplier<Codec<? extends DensityFunction>> NEGATE =
            () -> NegateDF.KEY_CODEC.codec();
    public static final Supplier<Codec<? extends DensityFunction>> CLAMP =
            () -> ClampDF.KEY_CODEC.codec();
    public static final Supplier<Codec<? extends DensityFunction>> ABS =
            () -> AbsDF.KEY_CODEC.codec();
    public static final Supplier<Codec<? extends DensityFunction>> MIN =
            () -> MinDF.KEY_CODEC.codec();
    public static final Supplier<Codec<? extends DensityFunction>> MAX =
            () -> MaxDF.KEY_CODEC.codec();
    public static final Supplier<Codec<? extends DensityFunction>> LERP =
            () -> LerpDF.KEY_CODEC.codec();
    public static final Supplier<Codec<? extends DensityFunction>> STEP =
            () -> StepDF.KEY_CODEC.codec();
    public static final Supplier<Codec<? extends DensityFunction>> DISTANCE =
            () -> DistanceDF.KEY_CODEC.codec();
    public static final Supplier<Codec<? extends DensityFunction>> TRANSLATE =
            () -> TranslateDF.KEY_CODEC.codec();
    public static final Supplier<Codec<? extends DensityFunction>> SCALE_COORD =
            () -> ScaleCoordDF.KEY_CODEC.codec();
    public static final Supplier<Codec<? extends DensityFunction>> REPEAT =
            () -> RepeatDF.KEY_CODEC.codec();
    public static final Supplier<Codec<? extends DensityFunction>> MASK_Y_RANGE =
            () -> MaskYRangeDF.KEY_CODEC.codec();

    // Neutral worldshape composers — theme-agnostic, combine with the primitives above.
    public static final Supplier<Codec<? extends DensityFunction>> SQUEEZE =
            () -> SqueezeDF.KEY_CODEC.codec();
    public static final Supplier<Codec<? extends DensityFunction>> Y_ENVELOPE =
            () -> YEnvelopeDF.KEY_CODEC.codec();
    public static final Supplier<Codec<? extends DensityFunction>> BLENDED_NOISE =
            () -> BlendedNoiseDF.KEY_CODEC.codec();
    public static final Supplier<Codec<? extends DensityFunction>> BAND_DENSITY =
            () -> BandDensityDF.KEY_CODEC.codec();

    // Neutral re-implementation of vanilla's package-private DensityFunctions.Mapped.QUARTER_NEGATIVE
    // (v -> v > 0 ? v : v*0.25). Same rationale as squeeze: vanilla's Mapped enum is unreachable
    // from outside, so the math is exposed here as a primitive. Pure value mapping, no terrain
    // semantics baked in.
    public static final Supplier<Codec<? extends DensityFunction>> QUARTER_NEGATIVE =
            () -> QuarterNegativeDF.KEY_CODEC.codec();

    // Neutral terrain-density composer — assembles the proven non-terraced surface formula
    // from three structural inputs (depth_field, factor, base_noise). No themes baked in;
    // the consumer holds all theme vocabulary in their depth_field.
    public static final Supplier<Codec<? extends DensityFunction>> SLOPED_DENSITY =
            () -> SlopedDensityDF.KEY_CODEC.codec();

    private IsekaiDensityFunctions() {}
}
