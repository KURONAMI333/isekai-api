package com.kuronami.isekaiapi.densityfunction;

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
 * Tone-compression primitive: clamp to [-1, 1] then map to {@code x/2 - x^3/24}. Mirrors
 * vanilla's {@code minecraft:squeeze} (a {@link net.minecraft.world.level.levelgen.densityfunction.DensityFunctions.Mapped}
 * with {@code Mapped.Type.SQUEEZE}), provided here because {@code Mapped} is package-private
 * in vanilla and can't be constructed programmatically from outside its package.
 *
 * <p>Used as the final-density tone shaper in the standard overworld pipeline — wrapping
 * the post-{@code blend_density} result with squeeze softens extreme-magnitude noise so
 * cave/wall surfaces don't become spiky.
 */
@ApiStatus.Internal
public record SqueezeDF(DensityFunction inner) implements CompositeDensityFunction {

    public static final MapCodec<SqueezeDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.CODEC.fieldOf("argument").forGetter(SqueezeDF::inner)
    ).apply(i, SqueezeDF::new));



    private double minValue() {
        // Squeeze on [-1, 1] is monotone-increasing, so image extremes are at -1 and 1:
        //   squeeze(-1) = -1/2 - (-1)/24 = -0.4583...
        //   squeeze( 1) =  1/2 -    1/24 =  0.4583...
        return -11.0 / 24.0;
    }
    private double maxValue() {
        return 11.0 / 24.0;
    }

    @Override public DensitySampler compileSampler(DensityFunction.CompileContext context) { return new Sampler(inner.compileSampler(context)); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { DensityFunction ninner = rule.rewrite(inner); return ninner == inner ? this : new SqueezeDF(ninner); }
    @Override public Interval range() { return Interval.of((float) minValue(), (float) maxValue()); }
    @Override public @DensityFunction.Axes int domainAxes() { return inner.domainAxes(); }
    @Override public MapCodec<SqueezeDF> codec() { return CODEC; }
    public record Sampler(DensitySampler inner) implements DensitySampler {
        @Override public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) { float clamped = Mth.clamp(inner.sampleValue(context, blockX, blockY, blockZ), -1.0F, 1.0F); return clamped / 2.0F - clamped * clamped * clamped / 24.0F; }
        @Override public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) { DensitySampler.sampleVolumeNaive(context, outputBuffer, volume, this); }
    }
}
