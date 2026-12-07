package com.kuronami.isekaiapi.impl.injection;

import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.jetbrains.annotations.ApiStatus;

/**
 * Handle the coexistence applier uses to swap a noise generator's settings
 * holder for a rebuilt one. Implemented by the settings mixin on
 * {@code NoiseBasedChunkGenerator}, which preserves the generator's original
 * settings key for its stability verdict.
 */
@ApiStatus.Internal
public interface NoiseSettingsReplaceable {

    /** Replace the generator's settings holder, preserving its original key. */
    void isekai$replaceSettings(Holder<NoiseGeneratorSettings> settings);
}
