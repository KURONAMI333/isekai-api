package com.kuronami.isekaiapi.densityfunction;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import org.jetbrains.annotations.ApiStatus;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/** Sample {@code f} at coordinates shifted by (dx, dy, dz). */
@ApiStatus.Internal
public record TranslateDF(DensityFunction f, double dx, double dy, double dz) implements CompositeDensityFunction {
    public static final MapCodec<TranslateDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.CODEC.fieldOf("f").forGetter(TranslateDF::f),
            Codec.DOUBLE.fieldOf("dx").forGetter(TranslateDF::dx),
            Codec.DOUBLE.fieldOf("dy").forGetter(TranslateDF::dy),
            Codec.DOUBLE.fieldOf("dz").forGetter(TranslateDF::dz)
    ).apply(i, TranslateDF::new));

    private double minValue() { return f.range().min(); }
    private double maxValue() { return f.range().max(); }

    @Override public DensitySampler compileSampler(DensityFunction.CompileContext context) { return new Sampler(f.compileSampler(context), dx, dy, dz); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { DensityFunction nf = rule.rewrite(f); return nf == f ? this : new TranslateDF(nf, dx, dy, dz); }
    @Override public Interval range() { return Interval.of((float) minValue(), (float) maxValue()); }
    @Override public @DensityFunction.Axes int domainAxes() { return f.domainAxes(); }
    @Override public MapCodec<TranslateDF> codec() { return CODEC; }
    public record Sampler(DensitySampler f, double dx, double dy, double dz) implements DensitySampler {
        @Override public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) { return f.sampleValue(context, Mth.floor(blockX - dx), Mth.floor(blockY - dy), Mth.floor(blockZ - dz)); }
        @Override public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) { DensitySampler.sampleVolumeNaive(context, outputBuffer, volume, this); }
    }
}
