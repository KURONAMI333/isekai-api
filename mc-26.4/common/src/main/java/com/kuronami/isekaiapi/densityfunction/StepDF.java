package com.kuronami.isekaiapi.densityfunction;

import com.mojang.serialization.Codec;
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

/** Step function: returns {@code low} if {@code value < threshold}, else {@code high}. */
@ApiStatus.Internal
public record StepDF(DensityFunction value, double threshold, DensityFunction low, DensityFunction high) implements CompositeDensityFunction {
    public static final MapCodec<StepDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.CODEC.fieldOf("value").forGetter(StepDF::value),
            Codec.DOUBLE.fieldOf("threshold").forGetter(StepDF::threshold),
            DensityFunction.CODEC.fieldOf("low").forGetter(StepDF::low),
            DensityFunction.CODEC.fieldOf("high").forGetter(StepDF::high)
    ).apply(i, StepDF::new));

    private double minValue() { return Math.min(low.range().min(), high.range().min()); }
    private double maxValue() { return Math.max(low.range().max(), high.range().max()); }
    @Override public DensitySampler compileSampler(DensityFunction.CompileContext context) { return new Sampler(value.compileSampler(context), threshold, low.compileSampler(context), high.compileSampler(context)); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { DensityFunction nvalue = rule.rewrite(value); DensityFunction nlow = rule.rewrite(low); DensityFunction nhigh = rule.rewrite(high); return nvalue == value && nlow == low && nhigh == high ? this : new StepDF(nvalue, threshold, nlow, nhigh); }
    @Override public Interval range() { return Interval.of((float) minValue(), (float) maxValue()); }
    @Override public @DensityFunction.Axes int domainAxes() { return value.domainAxes() | low.domainAxes() | high.domainAxes(); }
    @Override public MapCodec<StepDF> codec() { return CODEC; }
    public record Sampler(DensitySampler value, double threshold, DensitySampler low, DensitySampler high) implements DensitySampler {
        @Override public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) { return value.sampleValue(context, blockX, blockY, blockZ) < threshold ? low.sampleValue(context, blockX, blockY, blockZ) : high.sampleValue(context, blockX, blockY, blockZ); }
        @Override public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) { DensitySampler.sampleVolumeNaive(context, outputBuffer, volume, this); }
    }
}
