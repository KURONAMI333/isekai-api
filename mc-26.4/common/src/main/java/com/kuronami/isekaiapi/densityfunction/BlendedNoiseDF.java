package com.kuronami.isekaiapi.densityfunction;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import org.jetbrains.annotations.ApiStatus;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * Friendly wrapper around vanilla {@code old_blended_noise} with the {@code xz_scale} and
 * {@code y_scale} fixed at 0.25 (the value mainstream overworld-overlay mods converge on)
 * so consumers pick only the two intuitive knobs: feature size in xz and in y.
 *
 * <p>The underlying {@link BlendedNoise} is created directly as a {@code BlendedNoise} and
 * re-seeded by the standard NoiseRouter pass — no consumer-visible seed handling.
 *
 * <p>Bigger {@code sizeXz} = wider, less fragmented features.
 * Bigger {@code sizeY} = taller / longer-vertical-period features.
 * This primitive is theme-neutral: it produces fractal 3D noise, nothing terrain-shaped
 * by itself. Combine it with {@code band_density} / {@code y_envelope} to give it a shape.
 */
@ApiStatus.Internal
public record BlendedNoiseDF(double sizeXz, double sizeY, double smearMultiplier,
                             DensityFunction inner) implements CompositeDensityFunction {

    public static final MapCodec<BlendedNoiseDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.doubleRange(1.0, 1000.0).fieldOf("size_xz").forGetter(BlendedNoiseDF::sizeXz),
            Codec.doubleRange(1.0, 1000.0).fieldOf("size_y").forGetter(BlendedNoiseDF::sizeY),
            Codec.doubleRange(1.0, 8.0).optionalFieldOf("smear_multiplier", 8.0).forGetter(BlendedNoiseDF::smearMultiplier)
    ).apply(i, BlendedNoiseDF::fromParams));

    public static BlendedNoiseDF fromParams(double sizeXz, double sizeY, double smearMultiplier) {
        // xz_scale / y_scale fixed at 0.25 — mainstream overworld overlays converge on this
        // value; exposing it adds a knob no one tunes correctly.
        BlendedNoise noise = new BlendedNoise(0.25, 0.25, sizeXz, sizeY, smearMultiplier);
        return new BlendedNoiseDF(sizeXz, sizeY, smearMultiplier, noise);
    }

    private double minValue() { return inner.range().min(); }
    private double maxValue() { return inner.range().max(); }
    @Override public DensitySampler compileSampler(DensityFunction.CompileContext context) { return new Sampler(inner.compileSampler(context)); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { DensityFunction ninner = rule.rewrite(inner); return ninner == inner ? this : new BlendedNoiseDF(sizeXz, sizeY, smearMultiplier, ninner); }
    @Override public Interval range() { return Interval.of((float) minValue(), (float) maxValue()); }
    @Override public @DensityFunction.Axes int domainAxes() { return inner.domainAxes(); }
    @Override public MapCodec<BlendedNoiseDF> codec() { return CODEC; }
    public record Sampler(DensitySampler inner) implements DensitySampler {
        @Override public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) { return inner.sampleValue(context, blockX, blockY, blockZ); }
        @Override public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) { DensitySampler.sampleVolumeNaive(context, outputBuffer, volume, this); }
    }
}
