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
 * Neutral terrain-density composer: assemble the proven non-terraced surface formula from
 * three structural inputs. Encapsulates four pieces of tribal knowledge so a consumer never
 * has to learn them: (a) vanilla's {@code quarter_negative} exists, (b) the 4× post-amplifier,
 * (c) {@code base_noise} must stay at full weight or the surface voxel-terraces into
 * staircases, (d) {@code factor} above ~6 reintroduces terracing and turns coasts into cliffs.
 *
 * <p>Emits the tree {@code add(mul(4, quarter_negative(mul(depth_field, factor))), base_noise)}
 * — vanilla's {@code sloped_cheese} shape, exposed under a neutral name. Pair the result with
 * {@code minecraft:blend_density} + {@code minecraft:interpolated} in the {@code final_density}
 * slot, the same way you would any other density function.
 *
 * <p><b>Theme stays with the consumer.</b> {@code depth_field} is supplied by the consumer:
 * compose any {@code y_clamped_gradient} + xz-offset (continentalness, distance, custom noise,
 * spline-remapped erosion, anything) that expresses the world you want. This primitive
 * supplies only the structural amplifier + detail-noise composition that makes the result a
 * natural surface instead of a 2D-heightmap staircase.
 *
 * <p>Recommended pairing for ocean/island shapes: set {@code aquifers_enabled: false} in the
 * noise_settings. Aquifers place perched water that pours off coasts as waterfalls; turning
 * them off gives clean shorelines.
 */
@ApiStatus.Internal
public record SlopedDensityDF(DensityFunction depthField, double factor,
                              DensityFunction baseNoise, DensityFunction inner)
        implements CompositeDensityFunction {

    /** Hard ceiling on {@code factor}: above this, terracing returns and coasts become cliffs. */
    public static final double FACTOR_CEILING = 6.0;

    public static final MapCodec<SlopedDensityDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.CODEC.fieldOf("depth_field").forGetter(SlopedDensityDF::depthField),
            Codec.doubleRange(0.5, FACTOR_CEILING).optionalFieldOf("factor", 4.0).forGetter(SlopedDensityDF::factor),
            DensityFunction.CODEC.optionalFieldOf("base_noise", BlendedNoiseDF.fromParams(320.0, 240.0, 8.0))
                    .forGetter(SlopedDensityDF::baseNoise)
    ).apply(i, SlopedDensityDF::fromConfig));

    public static SlopedDensityDF fromConfig(DensityFunction depthField, double factor,
                                             DensityFunction baseNoise) {
        DensityFunction tree = build(depthField, factor, baseNoise);
        return new SlopedDensityDF(depthField, factor, baseNoise, tree);
    }

    /**
     * Build the proven non-terraced density tree. Public so future neutral composers can
     * delegate to it without going through the codec.
     */
    public static DensityFunction build(DensityFunction depthField, double factor,
                                        DensityFunction baseNoise) {
        DensityFunction shaped = DensityFunctions.mul(
                DensityFunctions.constant(4.0F),
                new QuarterNegativeDF(
                        DensityFunctions.mul(depthField, DensityFunctions.constant((float) factor))));
        return DensityFunctions.add(shaped, baseNoise);
    }



    private double minValue() { return inner.range().min(); }
    private double maxValue() { return inner.range().max(); }
    @Override public DensitySampler compileSampler(DensityFunction.CompileContext context) { return new Sampler(inner.compileSampler(context)); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { DensityFunction ndepth = rule.rewrite(depthField); DensityFunction nbase = rule.rewrite(baseNoise); DensityFunction ninner = rule.rewrite(inner); return ndepth == depthField && nbase == baseNoise && ninner == inner ? this : new SlopedDensityDF(ndepth, factor, nbase, ninner); }
    @Override public Interval range() { return Interval.of((float) minValue(), (float) maxValue()); }
    @Override public @DensityFunction.Axes int domainAxes() { return inner.domainAxes(); }
    @Override public MapCodec<SlopedDensityDF> codec() { return CODEC; }
    public record Sampler(DensitySampler inner) implements DensitySampler {
        @Override public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) { return inner.sampleValue(context, blockX, blockY, blockZ); }
        @Override public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) { DensitySampler.sampleVolumeNaive(context, outputBuffer, volume, this); }
    }
}
