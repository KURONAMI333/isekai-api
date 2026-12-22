package com.kuronami.isekaiapi.densityfunction;

import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pure-logic test for {@link QuarterNegativeDF}: {@code v > 0 ? v : v*0.25}. No game bootstrap
 * needed — a constant child DF + a trivial context exercise the math directly.
 */
class QuarterNegativeDFTest {

    private static final DensityFunction.CompileContext COMPILE_CONTEXT = new DensityFunction.CompileContext() {
        @Override public net.minecraft.world.level.levelgen.synth.Noise createNoiseSampler(net.minecraft.core.Holder<net.minecraft.world.level.levelgen.synth.NormalNoise> noise) { throw new UnsupportedOperationException("stub context"); }
        @Override public net.minecraft.util.RandomSource createRandom(net.minecraft.resources.Identifier id) { throw new UnsupportedOperationException("stub context"); }
        @Override public net.minecraft.util.RandomSource createEndIslandRandom() { throw new UnsupportedOperationException("stub context"); }
        @Override public net.minecraft.world.level.levelgen.VerticalAnchor.Context verticalAnchors() { throw new UnsupportedOperationException("stub context"); }
        @Override public net.minecraft.world.level.levelgen.densityfunction.op.upscale.Upscaler.Cache upscalerCache() { throw new UnsupportedOperationException("stub context"); }
    };

    private static double q(double v) {
        return new QuarterNegativeDF(DensityFunctions.constant((float) v)).compileSampler(COMPILE_CONTEXT)
                .sampleValue(net.minecraft.world.level.levelgen.densityfunction.SamplerContext.EMPTY_UNCACHED, 0, 0, 0);
    }

    @Test
    void positiveValuesPassThrough() {
        assertEquals(2.0, q(2.0), 1e-9);
        assertEquals(0.001, q(0.001), 1e-6);
    }

    @Test
    void negativeValuesAreQuartered() {
        assertEquals(-0.5, q(-2.0), 1e-9);
        assertEquals(-1.0, q(-4.0), 1e-9);
    }

    @Test
    void zeroStaysZero() {
        assertEquals(0.0, q(0.0), 1e-12);
    }

    @Test
    void minAndMaxAreMonotoneImages() {
        QuarterNegativeDF df = new QuarterNegativeDF(DensityFunctions.constant(-4.0F));
        assertEquals(-1.0, df.range().min(), 1e-9);
        assertEquals(-1.0, df.range().max(), 1e-9);
    }
}
