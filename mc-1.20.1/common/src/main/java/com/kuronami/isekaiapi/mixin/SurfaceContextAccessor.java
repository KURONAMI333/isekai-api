package com.kuronami.isekaiapi.mixin;

import net.minecraft.world.level.biome.Biome;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.function.Supplier;

/**
 * Read access to {@link SurfaceRules.Context}'s biome supplier. The 1.20.1 field is
 * package-private and the loader-neutral common compile cannot rely on the Access
 * Transformer widening being applied there, so the surface rules read it through here.
 */
@ApiStatus.Internal
@Mixin(SurfaceRules.Context.class)
public interface SurfaceContextAccessor {

    @Accessor("biome")
    Supplier<Holder<Biome>> isekai$biome();
}
