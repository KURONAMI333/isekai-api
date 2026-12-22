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

/** Sign reversal. Primitive: unary arithmetic. */
@ApiStatus.Internal
public record NegateDF(DensityFunction f) implements CompositeDensityFunction {
    public static final MapCodec<NegateDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.CODEC.fieldOf("f").forGetter(NegateDF::f)
    ).apply(i, NegateDF::new));

    private double minValue() { return -f.range().max(); }
    private double maxValue() { return -f.range().min(); }
    @Override public DensitySampler compileSampler(DensityFunction.CompileContext context) { return new Sampler(f.compileSampler(context)); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { DensityFunction nf = rule.rewrite(f); return nf == f ? this : new NegateDF(nf); }
    @Override public Interval range() { return Interval.of((float) minValue(), (float) maxValue()); }
    @Override public @DensityFunction.Axes int domainAxes() { return f.domainAxes(); }
    @Override public MapCodec<NegateDF> codec() { return CODEC; }
    public record Sampler(DensitySampler f) implements DensitySampler {
        @Override public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) { return -f.sampleValue(context, blockX, blockY, blockZ); }
        @Override public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) { DensitySampler.sampleVolumeNaive(context, outputBuffer, volume, this); }
    }
}
