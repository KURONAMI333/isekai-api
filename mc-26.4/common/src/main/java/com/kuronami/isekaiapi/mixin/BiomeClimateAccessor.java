package com.kuronami.isekaiapi.mixin;

import net.minecraft.world.level.biome.Biome;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Read access to a biome's climate bundle. Vanilla exposes the base
 * temperature but no downfall getter, and the diagnostics need both, so they
 * read the bundle directly — the same field the Fabric edit sink seeds from.
 * @since 3.1.0
 */
@ApiStatus.Internal
@Mixin(Biome.class)
public interface BiomeClimateAccessor {

    /** The biome's climate settings bundle. @since 3.1.0 */
    @Accessor("climateSettings")
    Biome.ClimateSettings isekai$climateSettings();
}
