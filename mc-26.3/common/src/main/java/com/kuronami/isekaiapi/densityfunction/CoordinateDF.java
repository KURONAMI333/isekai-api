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

/**
 * Raw coordinate on the chosen axis. Primitive: spatial reference.
 *
 * <p>{@link #minValue()} / {@link #maxValue()} are bounded by the world border (XZ) and
 * a wide safe Y window. Using {@code ±Double.MAX_VALUE} here would cause {@code Infinity}
 * propagation through {@link MultiplyDF}'s range arithmetic and poison the noise router's
 * branch pruning. The 30M XZ bound matches vanilla {@code WorldBorder.MAX_SIZE}; the Y
 * bound spans the widest plausible dimension height.
 */
@ApiStatus.Internal
public record CoordinateDF(Axis axis) implements DensityFunction {
    /** Vanilla {@code WorldBorder.MAX_SIZE / 2} — the absolute horizontal world bound. */
    private static final double XZ_BOUND = 30_000_000.0;
    /** Conservative Y bound that fits every plausible dimension height (vanilla overworld is 384). */
    private static final double Y_BOUND = 4_096.0;

    public static final MapCodec<CoordinateDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Axis.CODEC.fieldOf("axis").forGetter(CoordinateDF::axis)
    ).apply(i, CoordinateDF::new));

    private double minValue() { return axis == Axis.Y ? -Y_BOUND : -XZ_BOUND; }
    private double maxValue() { return axis == Axis.Y ? Y_BOUND : XZ_BOUND; }

    public enum Axis implements StringRepresentable {
        X("x"), Y("y"), Z("z");
        public static final Codec<Axis> CODEC = StringRepresentable.fromEnum(Axis::values);
        private final String n;
        Axis(String n) { this.n = n; }
        @Override public String getSerializedName() { return n; }
    }
    @Override public DensitySampler compileSampler(DensityFunction.CompileContext context) { return new Sampler(axis); }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) { return this; }
    @Override public Interval range() { return Interval.of((float) minValue(), (float) maxValue()); }
    @Override public @DensityFunction.Axes int domainAxes() { return switch (axis) { case X -> 1; case Y -> 2; case Z -> 4; }; }
    @Override public MapCodec<CoordinateDF> codec() { return CODEC; }
    public record Sampler(Axis axis) implements DensitySampler {
        @Override public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) { return switch (axis) { case X -> blockX; case Y -> blockY; case Z -> blockZ; }; }
        @Override public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) { DensitySampler.sampleVolumeNaive(context, outputBuffer, volume, this); }
    }
}
