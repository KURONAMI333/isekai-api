package com.kuronami.isekaiapi.densityfunction;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import org.jetbrains.annotations.ApiStatus;

/**
 * Y-band mask: returns {@code inside} when {@code ymin <= y <= ymax}, else {@code outside}.
 * Primitive for layered constructions (multi-layer worlds, surface bands, etc.).
 */
@ApiStatus.Internal
public record MaskYRangeDF(int ymin, int ymax, DensityFunction inside, DensityFunction outside) implements CompositeDensityFunction {
    public static final MapCodec<MaskYRangeDF> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.INT.fieldOf("ymin").forGetter(MaskYRangeDF::ymin),
            Codec.INT.fieldOf("ymax").forGetter(MaskYRangeDF::ymax),
            DensityFunction.HOLDER_HELPER_CODEC.fieldOf("inside").forGetter(MaskYRangeDF::inside),
            DensityFunction.HOLDER_HELPER_CODEC.fieldOf("outside").forGetter(MaskYRangeDF::outside)
    ).apply(i, MaskYRangeDF::new));
    static final KeyDispatchDataCodec<MaskYRangeDF> KEY_CODEC = new KeyDispatchDataCodec<>(CODEC.codec());

    @Override public double compute(FunctionContext ctx) {
        int y = ctx.blockY();
        return (y >= ymin && y <= ymax) ? inside.compute(ctx) : outside.compute(ctx);
    }
    @Override public DensityFunction mapAll(Visitor v) { return v.apply(new MaskYRangeDF(ymin, ymax, inside.mapAll(v), outside.mapAll(v))); }
    @Override public double minValue() { return Math.min(inside.minValue(), outside.minValue()); }
    @Override public double maxValue() { return Math.max(inside.maxValue(), outside.maxValue()); }
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { return KEY_CODEC; }
}
