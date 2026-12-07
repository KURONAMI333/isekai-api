package com.kuronami.isekaiapi.densityfunction;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import org.jetbrains.annotations.ApiStatus;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/** Euclidean distance from point (refX, refY, refZ). {@link Mode} selects 2D (xz) or full 3D. */
@ApiStatus.Internal
public record DistanceDF(double refX, double refY, double refZ, Mode mode) implements DensityFunction {
    public static final MapCodec<DistanceDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.DOUBLE.fieldOf("ref_x").forGetter(DistanceDF::refX),
            Codec.DOUBLE.fieldOf("ref_y").forGetter(DistanceDF::refY),
            Codec.DOUBLE.fieldOf("ref_z").forGetter(DistanceDF::refZ),
            Mode.CODEC.fieldOf("mode").forGetter(DistanceDF::mode)
    ).apply(i, DistanceDF::new));

    private double minValue() { return 0; }
    private double maxValue() { return Double.MAX_VALUE; }

    public enum Mode implements StringRepresentable {
        XZ("xz"), XYZ("xyz");
        public static final Codec<Mode> CODEC = StringRepresentable.fromEnum(Mode::values);
        private final String n;
        Mode(String n) { this.n = n; }
        @Override public String getSerializedName() { return n; }
    }
    @Override public DensitySampler compileSampler(DensityFunction.CompileContext context) { return new Sampler(refX, refY, refZ, mode); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { return this; }
    @Override public Interval range() { return Interval.of(0.0F, Float.MAX_VALUE); }
    @Override public @DensityFunction.Axes int domainAxes() { return mode == Mode.XZ ? (1 | 4) : (1 | 2 | 4); }
    @Override public MapCodec<DistanceDF> codec() { return CODEC; }
    public record Sampler(double refX, double refY, double refZ, Mode mode) implements DensitySampler {
        @Override public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) { double dx = blockX - refX; double dz = blockZ - refZ; if (mode == Mode.XZ) return (float) Math.sqrt(dx * dx + dz * dz); double dy = blockY - refY; return (float) Math.sqrt(dx * dx + dy * dy + dz * dz); }
        @Override public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) { DensitySampler.sampleVolumeNaive(context, outputBuffer, volume, this); }
    }
}
