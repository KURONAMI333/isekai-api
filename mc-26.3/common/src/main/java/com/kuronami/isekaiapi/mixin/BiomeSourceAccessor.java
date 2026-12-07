package com.kuronami.isekaiapi.mixin;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Set;
import java.util.function.Supplier;

/**
 * Replaces a biome source's memoized {@code possibleBiomes} supplier. Vanilla
 * memoizes the set once, so extending a multi-noise source's climate table
 * ({@code add_points}) after the set was computed — the integrated server
 * validates generators before the applier runs — would leave the new biomes
 * out of {@code possibleBiomes()} and therefore out of decoration entirely.
 * The points applier installs a fresh memoized supplier over the extended
 * rows right after mutating the table.
 */
@ApiStatus.Internal
@Mixin(BiomeSource.class)
public interface BiomeSourceAccessor {

    /** Replace the memoized possible-biomes supplier. */
    @Mutable
    @Accessor("possibleBiomes")
    void isekai$setPossibleBiomes(Supplier<Set<Holder<Biome>>> possibleBiomes);
}
