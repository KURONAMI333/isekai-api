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

/**
 * Tile {@code f} periodically in the XZ plane with periods {@code periodX, periodZ}.
 * Effectively maps {@code (x, z)} to {@code (x mod periodX, z mod periodZ)} before sampling.
 *
 * <p>Periods must be {@code > 0} — zero or negative would produce {@code NaN} terrain via
 * division-by-zero in the modulo and is rejected at codec decode time.
 */
@ApiStatus.Internal
public record RepeatDF(DensityFunction f, double periodX, double periodZ) implements CompositeDensityFunction {
    public static final MapCodec<RepeatDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.CODEC.fieldOf("f").forGetter(RepeatDF::f),
            Codec.doubleRange(0.0001, Double.MAX_VALUE).fieldOf("period_x").forGetter(RepeatDF::periodX),
            Codec.doubleRange(0.0001, Double.MAX_VALUE).fieldOf("period_z").forGetter(RepeatDF::periodZ)
    ).apply(i, RepeatDF::new));

    private double minValue() { return f.range().min(); }
    private double maxValue() { return f.range().max(); }

    @Override public DensitySampler compileSampler(DensityFunction.CompileContext context) { return new Sampler(f.compileSampler(context), periodX, periodZ); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { DensityFunction nf = rule.rewrite(f); return nf == f ? this : new RepeatDF(nf, periodX, periodZ); }
    @Override public Interval range() { return Interval.of((float) minValue(), (float) maxValue()); }
    @Override public @DensityFunction.Axes int domainAxes() { return f.domainAxes(); }
    @Override public MapCodec<RepeatDF> codec() { return CODEC; }
    public record Sampler(DensitySampler f, double periodX, double periodZ) implements DensitySampler {
        @Override public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) { int tx = Mth.floor(((blockX % periodX) + periodX) % periodX); int tz = Mth.floor(((blockZ % periodZ) + periodZ) % periodZ); return f.sampleValue(context, tx, blockY, tz); }
        @Override public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) { DensitySampler.sampleVolumeNaive(context, outputBuffer, volume, this); }
    }
}
