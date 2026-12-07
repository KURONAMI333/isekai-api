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

/** Clamp value to [min, max]. Primitive: value range. */
@ApiStatus.Internal
public record ClampDF(DensityFunction f, double min, double max) implements CompositeDensityFunction {
    public static final MapCodec<ClampDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.CODEC.fieldOf("f").forGetter(ClampDF::f),
            Codec.DOUBLE.fieldOf("min").forGetter(ClampDF::min),
            Codec.DOUBLE.fieldOf("max").forGetter(ClampDF::max)
    ).apply(i, ClampDF::new));

    private double minValue() { return Math.max(min, f.range().min()); }
    private double maxValue() { return Math.min(max, f.range().max()); }
    @Override public DensitySampler compileSampler(DensityFunction.CompileContext context) { return new Sampler(f.compileSampler(context), min, max); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { DensityFunction nf = rule.rewrite(f); return nf == f ? this : new ClampDF(nf, min, max); }
    @Override public Interval range() { return Interval.of((float) minValue(), (float) maxValue()); }
    @Override public @DensityFunction.Axes int domainAxes() { return f.domainAxes(); }
    @Override public MapCodec<ClampDF> codec() { return CODEC; }
    public record Sampler(DensitySampler f, double min, double max) implements DensitySampler {
        @Override public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) { float v = f.sampleValue(context, blockX, blockY, blockZ); return v < min ? (float) min : (v > max ? (float) max : v); }
        @Override public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) { DensitySampler.sampleVolumeNaive(context, outputBuffer, volume, this); }
    }
}
