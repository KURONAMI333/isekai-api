package com.kuronami.isekaiapi.densityfunction;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import org.jetbrains.annotations.ApiStatus;

/** Sign reversal. Primitive: unary arithmetic. */
@ApiStatus.Internal
public record NegateDF(DensityFunction f) implements CompositeDensityFunction {
    public static final MapCodec<NegateDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.CODEC.fieldOf("f").forGetter(NegateDF::f)
    ).apply(i, NegateDF::new));
    static final KeyDispatchDataCodec<NegateDF> KEY_CODEC = new KeyDispatchDataCodec<>(CODEC);

    @Override public double compute(FunctionContext ctx) { return -f.compute(ctx); }
    @Override public DensityFunction mapChildren(Visitor v) { return new NegateDF(v.apply(f)); }
    @Override public double minValue() { return -f.maxValue(); }
    @Override public double maxValue() { return -f.minValue(); }
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { return KEY_CODEC; }
}
