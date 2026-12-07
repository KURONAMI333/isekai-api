package com.kuronami.isekaiapi.densityfunction;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import org.jetbrains.annotations.ApiStatus;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * Maps {@code v -> (v > 0 ? v : v*0.25)} — vanilla's {@code minecraft:quarter_negative}
 * ({@link net.minecraft.world.level.levelgen.densityfunction.DensityFunctions.Mapped} with
 * {@code Mapped.Type.QUARTER_NEGATIVE}), reimplemented here because {@code Mapped} and its
 * {@code Type} enum are package-private in vanilla and cannot be constructed from outside —
 * the same reason {@link SqueezeDF} reimplements squeeze.
 *
 * <p>Why it matters for terrain: in the vanilla {@code sloped_cheese} chain the (depth*factor)
 * field is passed through {@code quarter_negative} before amplification, which makes the
 * terrain SOLID quickly below the surface (positive density preserved) while keeping the
 * AIR side gentle (negative density quartered). Without it the surface gradient is symmetric
 * and islands turn to floating overhangs. {@link SlopedDensityDF} relies on it.
 */
@ApiStatus.Internal
public record QuarterNegativeDF(DensityFunction inner) implements CompositeDensityFunction {

    public static final MapCodec<QuarterNegativeDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.CODEC.fieldOf("argument").forGetter(QuarterNegativeDF::inner)
    ).apply(i, QuarterNegativeDF::new));



    private double minValue() {
        double m = inner.range().min();
        return m > 0.0 ? m : m * 0.25;
    }

    private double maxValue() {
        // quarter_negative is monotone non-decreasing, so the max image is at the max input.
        double mx = inner.range().max();
        return mx > 0.0 ? mx : mx * 0.25;
    }

    @Override public DensitySampler compileSampler(DensityFunction.CompileContext context) { return new Sampler(inner.compileSampler(context)); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { DensityFunction ninner = rule.rewrite(inner); return ninner == inner ? this : new QuarterNegativeDF(ninner); }
    @Override public Interval range() { return Interval.of((float) minValue(), (float) maxValue()); }
    @Override public @DensityFunction.Axes int domainAxes() { return inner.domainAxes(); }
    @Override public MapCodec<QuarterNegativeDF> codec() { return CODEC; }
    public record Sampler(DensitySampler inner) implements DensitySampler {
        @Override public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) { float v = inner.sampleValue(context, blockX, blockY, blockZ); return v > 0.0F ? v : v * 0.25F; }
        @Override public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) { DensitySampler.sampleVolumeNaive(context, outputBuffer, volume, this); }
    }
}
