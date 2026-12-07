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

/** Constant value. Primitive: scalar. */
@ApiStatus.Internal
public record ConstantDF(double value) implements DensityFunction {
    public static final MapCodec<ConstantDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.DOUBLE.fieldOf("value").forGetter(ConstantDF::value)
    ).apply(i, ConstantDF::new));

    private double minValue() { return value; }
    private double maxValue() { return value; }
    @Override public DensitySampler compileSampler(DensityFunction.CompileContext context) { return new Sampler((float) value); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { return this; }
    @Override public Interval range() { return Interval.ofExact((float) value); }
    @Override public @DensityFunction.Axes int domainAxes() { return 0; }
    @Override public MapCodec<ConstantDF> codec() { return CODEC; }
    public record Sampler(float value) implements DensitySampler {
        @Override public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) { return value; }
        @Override public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) { DensitySampler.sampleVolumeNaive(context, outputBuffer, volume, this); }
    }
}
