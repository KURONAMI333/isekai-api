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

/** Pointwise maximum. Primitive: binary combinator. */
@ApiStatus.Internal
public record MaxDF(DensityFunction a, DensityFunction b) implements CompositeDensityFunction {
    public static final MapCodec<MaxDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.CODEC.fieldOf("a").forGetter(MaxDF::a),
            DensityFunction.CODEC.fieldOf("b").forGetter(MaxDF::b)
    ).apply(i, MaxDF::new));

    private double minValue() { return Math.max(a.range().min(), b.range().min()); }
    private double maxValue() { return Math.max(a.range().max(), b.range().max()); }
    @Override public DensitySampler compileSampler(DensityFunction.CompileContext context) { return new Sampler(a.compileSampler(context), b.compileSampler(context)); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { DensityFunction na = rule.rewrite(a); DensityFunction nb = rule.rewrite(b); return na == a && nb == b ? this : new MaxDF(na, nb); }
    @Override public Interval range() { return Interval.of((float) minValue(), (float) maxValue()); }
    @Override public @DensityFunction.Axes int domainAxes() { return a.domainAxes() | b.domainAxes(); }
    @Override public MapCodec<MaxDF> codec() { return CODEC; }
    public record Sampler(DensitySampler a, DensitySampler b) implements DensitySampler {
        @Override public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) { return Math.max(a.sampleValue(context, blockX, blockY, blockZ), b.sampleValue(context, blockX, blockY, blockZ)); }
        @Override public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) { DensitySampler.sampleVolumeNaive(context, outputBuffer, volume, this); }
    }
}
