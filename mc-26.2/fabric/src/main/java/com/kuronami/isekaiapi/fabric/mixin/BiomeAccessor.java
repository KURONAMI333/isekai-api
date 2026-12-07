package com.kuronami.isekaiapi.fabric.mixin;

import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Field access for the biome's four settings bundles. The edit sink reads the live
 * bundles to seed its working copies and writes replacements back through the
 * mutable setters at flush time; untouched aspects are never written.
 */
@ApiStatus.Internal
@Mixin(Biome.class)
public interface BiomeAccessor {

    @Accessor("generationSettings")
    BiomeGenerationSettings isekai$generationSettings();

    @Accessor("climateSettings")
    Biome.ClimateSettings isekai$climateSettings();

    @Accessor("specialEffects")
    BiomeSpecialEffects isekai$specialEffects();

    @Accessor("mobSettings")
    MobSpawnSettings isekai$mobSettings();

    @Accessor("attributes")
    EnvironmentAttributeMap isekai$attributes();

    @Mutable
    @Accessor("generationSettings")
    void isekai$setGenerationSettings(BiomeGenerationSettings settings);

    @Mutable
    @Accessor("climateSettings")
    void isekai$setClimateSettings(Biome.ClimateSettings settings);

    @Mutable
    @Accessor("specialEffects")
    void isekai$setSpecialEffects(BiomeSpecialEffects effects);

    @Mutable
    @Accessor("mobSettings")
    void isekai$setMobSettings(MobSpawnSettings settings);

    @Mutable
    @Accessor("attributes")
    void isekai$setAttributes(EnvironmentAttributeMap attributes);
}
