package com.kuronami.isekaiapi.mixin;

import com.mojang.datafixers.util.Either;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Reads a multi-noise source's parameter either: a direct climate table on
 * the left, or a shared preset holder on the right. The climate-point
 * applier needs the distinction — extending a preset's table mutates every
 * dimension sharing that preset, which must be logged, while a direct table
 * belongs to this source alone.
 */
@ApiStatus.Internal
@Mixin(MultiNoiseBiomeSource.class)
public interface MultiNoiseBiomeSourceAccessor {

    /** The source's parameters either (direct table or shared preset). */
    @Accessor("parameters")
    Either<Climate.ParameterList<Holder<Biome>>, Holder<MultiNoiseBiomeSourceParameterList>>
            isekai$parameters();
}
