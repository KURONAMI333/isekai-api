package com.kuronami.isekaiapi.mixin;

import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;
import java.util.function.Supplier;

/**
 * Replaces a generator's biome source (and its memoized feature-steps
 * supplier) in place. The coexistence applier wraps the live
 * {@code LevelStem} generators at server start, before any level or chunk
 * exists, so the wrapped source is the one generation actually samples.
 *
 * <p>The feature-steps supplier must be replaced along with the source:
 * vanilla memoizes it from the pre-wrap source's possible biomes, and the
 * replacement biomes would otherwise never be sorted into decoration steps.
 * (NeoForge grows a {@code refreshFeaturesPerStep} helper for exactly this;
 * vanilla and Fabric have no such method, so the applier rebuilds the
 * supplier itself through the second accessor.)
 */
@ApiStatus.Internal
@Mixin(ChunkGenerator.class)
public interface ChunkGeneratorBiomeSourceAccessor {

    /** Replace the generator's biome source. */
    @Mutable
    @Accessor("biomeSource")
    void isekai$setBiomeSource(BiomeSource biomeSource);

    /** Replace the memoized feature-steps supplier. */
    @Mutable
    @Accessor("featuresPerStep")
    void isekai$setFeaturesPerStep(Supplier<List<FeatureSorter.StepFeatureData>> featuresPerStep);

    /** The feature-steps supplier currently installed (diagnostics/tests). */
    @Accessor("featuresPerStep")
    Supplier<List<FeatureSorter.StepFeatureData>> isekai$featuresPerStep();
}
