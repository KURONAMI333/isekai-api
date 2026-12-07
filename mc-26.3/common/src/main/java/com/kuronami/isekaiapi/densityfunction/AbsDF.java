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

/** Absolute value. Primitive: unary. */
@ApiStatus.Internal
public record AbsDF(DensityFunction f) implements CompositeDensityFunction {
    public static final MapCodec<AbsDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.CODEC.fieldOf("f").forGetter(AbsDF::f)
    ).apply(i, AbsDF::new));

    private double minValue() {
        return (f.range().min() <= 0 && f.range().max() >= 0) ? 0 : Math.min(Math.abs(f.range().min()), Math.abs(f.range().max()));
    }
    private double maxValue() { return Math.max(Math.abs(f.range().min()), Math.abs(f.range().max())); }
    @Override public DensitySampler compileSampler(DensityFunction.CompileContext context) { return new Sampler(f.compileSampler(context)); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { DensityFunction nf = rule.rewrite(f); return nf == f ? this : new AbsDF(nf); }
    @Override public Interval range() { return Interval.of((float) minValue(), (float) maxValue()); }
    @Override public @DensityFunction.Axes int domainAxes() { return f.domainAxes(); }
    @Override public MapCodec<AbsDF> codec() { return CODEC; }
    public record Sampler(DensitySampler f) implements DensitySampler {
        @Override public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) { return Math.abs(f.sampleValue(context, blockX, blockY, blockZ)); }
        @Override public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) { DensitySampler.sampleVolumeNaive(context, outputBuffer, volume, this); }
    }
}
