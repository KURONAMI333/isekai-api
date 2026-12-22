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

/**
 * Y-band mask: returns {@code inside} when {@code ymin <= y <= ymax}, else {@code outside}.
 * Primitive for layered constructions (multi-layer worlds, surface bands, etc.).
 */
@ApiStatus.Internal
public record MaskYRangeDF(int ymin, int ymax, DensityFunction inside, DensityFunction outside) implements CompositeDensityFunction {
    public static final MapCodec<MaskYRangeDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.INT.fieldOf("ymin").forGetter(MaskYRangeDF::ymin),
            Codec.INT.fieldOf("ymax").forGetter(MaskYRangeDF::ymax),
            DensityFunction.CODEC.fieldOf("inside").forGetter(MaskYRangeDF::inside),
            DensityFunction.CODEC.fieldOf("outside").forGetter(MaskYRangeDF::outside)
    ).apply(i, MaskYRangeDF::new));

    private double minValue() { return Math.min(inside.range().min(), outside.range().min()); }
    private double maxValue() { return Math.max(inside.range().max(), outside.range().max()); }
    @Override public DensitySampler compileSampler(DensityFunction.CompileContext context) { return new Sampler(ymin, ymax, inside.compileSampler(context), outside.compileSampler(context)); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { DensityFunction ninside = rule.rewrite(inside); DensityFunction noutside = rule.rewrite(outside); return ninside == inside && noutside == outside ? this : new MaskYRangeDF(ymin, ymax, ninside, noutside); }
    @Override public Interval range() { return Interval.of((float) minValue(), (float) maxValue()); }
    @Override public @DensityFunction.Axes int domainAxes() { return 2 | inside.domainAxes() | outside.domainAxes(); }
    @Override public MapCodec<MaskYRangeDF> codec() { return CODEC; }
    public record Sampler(int ymin, int ymax, DensitySampler inside, DensitySampler outside) implements DensitySampler {
        @Override public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) { return blockY >= ymin && blockY <= ymax ? inside.sampleValue(context, blockX, blockY, blockZ) : outside.sampleValue(context, blockX, blockY, blockZ); }
        @Override public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) { DensitySampler.sampleVolumeNaive(context, outputBuffer, volume, this); }
    }
}
