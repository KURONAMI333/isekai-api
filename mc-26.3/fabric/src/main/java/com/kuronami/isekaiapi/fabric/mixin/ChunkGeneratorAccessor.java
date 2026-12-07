package com.kuronami.isekaiapi.fabric.mixin;

import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;
import java.util.function.Supplier;

/**
 * Replaces a generator's memoized {@code featuresPerStep} after the biome edit
 * pass. Vanilla builds that supplier once from the pre-edit biome settings, so
 * features the worldshape pass added or removed would never reach decoration
 * until the replacement lands.
 */
@ApiStatus.Internal
@Mixin(ChunkGenerator.class)
public interface ChunkGeneratorAccessor {

    @Mutable
    @Accessor("featuresPerStep")
    void isekai$setFeaturesPerStep(Supplier<List<FeatureSorter.StepFeatureData>> featuresPerStep);
}
