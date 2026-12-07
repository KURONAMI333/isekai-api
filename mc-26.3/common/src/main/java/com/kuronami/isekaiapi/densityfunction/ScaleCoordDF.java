package com.kuronami.isekaiapi.densityfunction;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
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
 * Sample {@code f} at coordinates scaled by (sx, sy, sz). Negative factors mirror the axis.
 * sx=sy=sz=1.0 is identity. sx=2.0 stretches the function horizontally by 2x.
 *
 * <p>Scale factors must be non-zero — zero would divide by zero and produce {@code NaN}
 * terrain. Negative is allowed (mirrors the axis) and validated at codec decode time.
 */
@ApiStatus.Internal
public record ScaleCoordDF(DensityFunction f, double sx, double sy, double sz) implements CompositeDensityFunction {
    private static final Codec<Double> NONZERO_DOUBLE = Codec.DOUBLE.validate(d ->
            d == 0.0 ? DataResult.error(() -> "scale factor must be non-zero")
                     : DataResult.success(d));

    public static final MapCodec<ScaleCoordDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.CODEC.fieldOf("f").forGetter(ScaleCoordDF::f),
            NONZERO_DOUBLE.fieldOf("sx").forGetter(ScaleCoordDF::sx),
            NONZERO_DOUBLE.fieldOf("sy").forGetter(ScaleCoordDF::sy),
            NONZERO_DOUBLE.fieldOf("sz").forGetter(ScaleCoordDF::sz)
    ).apply(i, ScaleCoordDF::new));

    private double minValue() { return f.range().min(); }
    private double maxValue() { return f.range().max(); }

    @Override public DensitySampler compileSampler(DensityFunction.CompileContext context) { return new Sampler(f.compileSampler(context), sx, sy, sz); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { DensityFunction nf = rule.rewrite(f); return nf == f ? this : new ScaleCoordDF(nf, sx, sy, sz); }
    @Override public Interval range() { return Interval.of((float) minValue(), (float) maxValue()); }
    @Override public @DensityFunction.Axes int domainAxes() { return f.domainAxes(); }
    @Override public MapCodec<ScaleCoordDF> codec() { return CODEC; }
    public record Sampler(DensitySampler f, double sx, double sy, double sz) implements DensitySampler {
        @Override public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) { return f.sampleValue(context, Mth.floor(blockX / sx), Mth.floor(blockY / sy), Mth.floor(blockZ / sz)); }
        @Override public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) { DensitySampler.sampleVolumeNaive(context, outputBuffer, volume, this); }
    }
}
