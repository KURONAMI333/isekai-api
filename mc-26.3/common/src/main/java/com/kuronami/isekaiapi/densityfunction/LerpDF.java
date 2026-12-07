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

/** Linear interpolation: t * b + (1 - t) * a. {@code t} clamped to [0, 1]. */
@ApiStatus.Internal
public record LerpDF(DensityFunction t, DensityFunction a, DensityFunction b) implements CompositeDensityFunction {
    public static final MapCodec<LerpDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.CODEC.fieldOf("t").forGetter(LerpDF::t),
            DensityFunction.CODEC.fieldOf("a").forGetter(LerpDF::a),
            DensityFunction.CODEC.fieldOf("b").forGetter(LerpDF::b)
    ).apply(i, LerpDF::new));

    private double minValue() { return Math.min(a.range().min(), b.range().min()); }
    private double maxValue() { return Math.max(a.range().max(), b.range().max()); }
    @Override public DensitySampler compileSampler(DensityFunction.CompileContext context) { return new Sampler(t.compileSampler(context), a.compileSampler(context), b.compileSampler(context)); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { DensityFunction nt = rule.rewrite(t); DensityFunction na = rule.rewrite(a); DensityFunction nb = rule.rewrite(b); return nt == t && na == a && nb == b ? this : new LerpDF(nt, na, nb); }
    @Override public Interval range() { return Interval.of((float) minValue(), (float) maxValue()); }
    @Override public @DensityFunction.Axes int domainAxes() { return t.domainAxes() | a.domainAxes() | b.domainAxes(); }
    @Override public MapCodec<LerpDF> codec() { return CODEC; }
    public record Sampler(DensitySampler t, DensitySampler a, DensitySampler b) implements DensitySampler {
        @Override public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) { double tv = t.sampleValue(context, blockX, blockY, blockZ); if (tv < 0) tv = 0; else if (tv > 1) tv = 1; return (float) (tv * b.sampleValue(context, blockX, blockY, blockZ) + (1.0 - tv) * a.sampleValue(context, blockX, blockY, blockZ)); }
        @Override public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) { DensitySampler.sampleVolumeNaive(context, outputBuffer, volume, this); }
    }
}
