package com.kuronami.isekaiapi.densityfunction;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import org.jetbrains.annotations.ApiStatus;

/** Constant value. Primitive: scalar. */
@ApiStatus.Internal
public record ConstantDF(double value) implements DensityFunction.SimpleFunction {
    public static final MapCodec<ConstantDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.DOUBLE.fieldOf("value").forGetter(ConstantDF::value)
    ).apply(i, ConstantDF::new));
    static final KeyDispatchDataCodec<ConstantDF> KEY_CODEC = new KeyDispatchDataCodec<>(CODEC.codec());

    @Override public double compute(FunctionContext ctx) { return value; }
    @Override public double minValue() { return value; }
    @Override public double maxValue() { return value; }
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { return KEY_CODEC; }
}
