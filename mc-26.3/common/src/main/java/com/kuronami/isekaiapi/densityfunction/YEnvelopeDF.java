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
 * Pure Y-axis mask: returns 1.0 inside the active band {@code [activeMinY, activeMaxY]},
 * 0.0 outside, with a linear {@code gradientWidth}-block transition at each end. When
 * {@code inverted} is true the polarity flips (1 outside, 0 inside) — that's the foundation
 * for hollow-shell / inverted-overworld terrain shapes.
 *
 * <p>Composes with a noise source via multiplication: {@code y_envelope * noise} keeps
 * noise contributions only inside the active band. Pair with arithmetic offsets (constant +
 * mul) to build any band-shaped terrain — sky islands, hollow rings, capped mountains.
 *
 * <p>Leaf primitive — holds no inner density function.
 */
@ApiStatus.Internal
public record YEnvelopeDF(int activeMinY, int activeMaxY, int gradientWidth, boolean inverted)
        implements DensityFunction {

    public static final MapCodec<YEnvelopeDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.INT.fieldOf("active_min_y").forGetter(YEnvelopeDF::activeMinY),
            Codec.INT.fieldOf("active_max_y").forGetter(YEnvelopeDF::activeMaxY),
            Codec.INT.optionalFieldOf("gradient_width", 30).forGetter(YEnvelopeDF::gradientWidth),
            Codec.BOOL.optionalFieldOf("invert", false).forGetter(YEnvelopeDF::inverted)
    ).apply(i, YEnvelopeDF::new));

    public YEnvelopeDF {
        if (activeMaxY <= activeMinY) {
            throw new IllegalArgumentException(
                    "y_envelope: active_max_y (" + activeMaxY + ") must be > active_min_y (" + activeMinY + ")");
        }
        if (gradientWidth < 0) {
            throw new IllegalArgumentException("y_envelope: gradient_width must be >= 0: " + gradientWidth);
        }
    }


    /**
     * Trapezoid envelope: ramps 0→1 over {@code [activeMinY - gradientWidth, activeMinY]},
     * stays at 1 through the active band, ramps 1→0 over {@code [activeMaxY, activeMaxY +
     * gradientWidth]}, then 0 outside.
     */
    private double envelopeValue(int y) {
        if (gradientWidth == 0) {
            return (y >= activeMinY && y <= activeMaxY) ? 1.0 : 0.0;
        }
        if (y < activeMinY - gradientWidth || y > activeMaxY + gradientWidth) return 0.0;
        if (y >= activeMinY && y <= activeMaxY) return 1.0;
        if (y < activeMinY) {
            return Mth.clamp((double)(y - (activeMinY - gradientWidth)) / gradientWidth, 0.0, 1.0);
        }
        // y > activeMaxY
        return Mth.clamp((double)((activeMaxY + gradientWidth) - y) / gradientWidth, 0.0, 1.0);
    }

    private double minValue() { return 0.0; }
    private double maxValue() { return 1.0; }
    @Override public DensitySampler compileSampler(DensityFunction.CompileContext context) { return new Sampler(this); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { return this; }
    @Override public Interval range() { return Interval.of((float) minValue(), (float) maxValue()); }
    @Override public @DensityFunction.Axes int domainAxes() { return 2; }
    @Override public MapCodec<YEnvelopeDF> codec() { return CODEC; }
    public record Sampler(YEnvelopeDF outer) implements DensitySampler {
        @Override public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) { double inside = outer.envelopeValue(blockY); return (float) (outer.inverted() ? 1.0 - inside : inside); }
        @Override public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) { DensitySampler.sampleVolumeNaive(context, outputBuffer, volume, this); }
    }
}
