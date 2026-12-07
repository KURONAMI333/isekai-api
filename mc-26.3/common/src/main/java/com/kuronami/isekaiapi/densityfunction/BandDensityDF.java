package com.kuronami.isekaiapi.densityfunction;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import org.jetbrains.annotations.ApiStatus;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * High-level convenience composer for "noise visible only inside a Y-band" terrain shapes.
 * Equivalent to writing by hand:
 *
 * <pre>{@code
 * add(-0.05,
 *   add(-0.1,
 *     mul(y_envelope_bottom,
 *       add(0.1, add(-0.2,
 *         mul(y_envelope_top,
 *           add(0.2, add(-0.13, noise))))))))
 * }</pre>
 *
 * (The outer constants sum to a negative offset outside the active band, so density stays
 * below the solid threshold there and chunks stay empty.) Takes any {@link DensityFunction}
 * as the noise source — {@link BlendedNoiseDF} is the most common choice but you can pass
 * anything.
 *
 * <p>{@code invert} flips the two Y envelopes, producing terrain that hangs from the top
 * of the active band instead of sitting at the bottom (mirror across the band midpoint).
 *
 * <p>This composer is intentionally theme-neutral — it doesn't reference "sky", "flipped",
 * or any consumer concept. Consumers name their own world; Isekai just supplies the
 * primitive that the named worlds use.
 */
@ApiStatus.Internal
public record BandDensityDF(
        int activeMinY,
        int activeMaxY,
        int gradientWidth,
        boolean inverted,
        double solidityBias,
        DensityFunction noise,
        DensityFunction inner
) implements CompositeDensityFunction {

    public static final MapCodec<BandDensityDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.INT.fieldOf("active_min_y").forGetter(BandDensityDF::activeMinY),
            Codec.INT.fieldOf("active_max_y").forGetter(BandDensityDF::activeMaxY),
            Codec.INT.optionalFieldOf("gradient_width", 30).forGetter(BandDensityDF::gradientWidth),
            Codec.BOOL.optionalFieldOf("invert", false).forGetter(BandDensityDF::inverted),
            Codec.doubleRange(-1.0, 1.0).optionalFieldOf("solidity_bias", 0.0).forGetter(BandDensityDF::solidityBias),
            DensityFunction.CODEC.fieldOf("noise").forGetter(BandDensityDF::noise)
    ).apply(i, BandDensityDF::fromConfig));

    public static BandDensityDF fromConfig(int activeMinY, int activeMaxY, int gradientWidth,
                                            boolean invert, double solidityBias, DensityFunction noise) {
        if (activeMaxY <= activeMinY) {
            throw new IllegalArgumentException(
                    "band_density: active_max_y (" + activeMaxY + ") must be > active_min_y (" + activeMinY + ")");
        }
        if (gradientWidth < 1) {
            // Negative width inverts the boundary ramp; zero width makes the underlying
            // y_clamped_gradient compute 0/0 = NaN on the exact boundary plane (NaN density
            // leaves the surface/aquifer decision undefined for that slab). Require >= 1.
            throw new IllegalArgumentException(
                    "band_density: gradient_width must be >= 1: " + gradientWidth);
        }
        DensityFunction tree = buildInner(activeMinY, activeMaxY, gradientWidth, invert, solidityBias, noise);
        return new BandDensityDF(activeMinY, activeMaxY, gradientWidth, invert, solidityBias, noise, tree);
    }

    private static DensityFunction buildInner(int minY, int maxY, int gradWidth, boolean invert,
                                              double solidityBias, DensityFunction noise) {
        int bottomFrom = minY - gradWidth;
        int bottomTo = minY;
        int topFrom = maxY;
        int topTo = maxY + gradWidth;

        // The "inside-band" envelope: 1 inside [minY, maxY], 0 outside, linear ramp through
        // gradient_width at each end. This is the product of two y_clamped_gradients —
        // one that lifts from 0→1 at the bottom boundary, one that drops from 1→0 at the
        // top.
        DensityFunction insideEnvelope = DensityFunctions.mul(
                DensityFunctions.yClampedGradient(bottomFrom, bottomTo, 0.0F, 1.0F),
                DensityFunctions.yClampedGradient(topFrom, topTo, 1.0F, 0.0F));

        // For invert=true (continuous terrain ABOVE and BELOW the band, void INSIDE),
        // flip polarity: 0 inside, 1 outside. Single envelope, not AND of two — the AND
        // of two "outside" masks is geometrically inconsistent (only 1 at simultaneous
        // top-and-bottom-outside positions, which is empty).
        DensityFunction envelope = invert
                ? DensityFunctions.add(DensityFunctions.constant(1.0F),
                        DensityFunctions.mul(DensityFunctions.constant(-1.0F), insideEnvelope))
                : insideEnvelope;

        // Apply solidity_bias by shifting the inner noise toward solid (positive). At
        // bias=0 the band is mostly void with sparse positive-density blobs (scattered
        // islands); at bias=0.4+ density is positive across most of the band (continuous
        // terrain with occasional gaps).
        DensityFunction core = DensityFunctions.add(
                DensityFunctions.constant((float) (0.2 + solidityBias)),
                DensityFunctions.add(DensityFunctions.constant(-0.13F), noise));

        // Outer offsets: the four constants (-0.05, -0.1, +0.1, -0.2) sum to -0.25, so
        // OUTSIDE the envelope (envelope=0) the result is -0.25 (well below the solid
        // threshold → void). INSIDE (envelope=1) it is noise + 0.07 + solidity_bias - 0.25
        // = noise + solidity_bias - 0.18 (terrain where noise+bias clears 0.18).
        return DensityFunctions.add(
                DensityFunctions.constant(-0.05F),
                DensityFunctions.add(DensityFunctions.constant(-0.1F),
                        DensityFunctions.add(
                                DensityFunctions.constant(0.1F),
                                DensityFunctions.add(DensityFunctions.constant(-0.2F),
                                        DensityFunctions.mul(envelope, core)))));
    }

    private double minValue() { return inner.range().min(); }
    private double maxValue() { return inner.range().max(); }
    @Override public DensitySampler compileSampler(DensityFunction.CompileContext context) { return new Sampler(inner.compileSampler(context)); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { DensityFunction nnoise = rule.rewrite(noise); DensityFunction ninner = rule.rewrite(inner); return nnoise == noise && ninner == inner ? this : new BandDensityDF(activeMinY, activeMaxY, gradientWidth, inverted, solidityBias, nnoise, ninner); }
    @Override public Interval range() { return Interval.of((float) minValue(), (float) maxValue()); }
    @Override public @DensityFunction.Axes int domainAxes() { return inner.domainAxes(); }
    @Override public MapCodec<BandDensityDF> codec() { return CODEC; }
    public record Sampler(DensitySampler inner) implements DensitySampler {
        @Override public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) { return inner.sampleValue(context, blockX, blockY, blockZ); }
        @Override public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) { DensitySampler.sampleVolumeNaive(context, outputBuffer, volume, this); }
    }
}
