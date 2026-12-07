package com.kuronami.isekaiapi.platform.neoforge;

import com.kuronami.isekaiapi.platform.BiomeEditSink;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.biome.AmbientAdditionsSettings;
import net.minecraft.world.level.biome.AmbientMoodSettings;
import net.minecraft.world.level.biome.AmbientParticleSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.neoforged.neoforge.common.world.BiomeGenerationSettingsBuilder;
import net.neoforged.neoforge.common.world.BiomeSpecialEffectsBuilder;
import net.neoforged.neoforge.common.world.ClimateSettingsBuilder;
import net.neoforged.neoforge.common.world.MobSpawnSettingsBuilder;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;
import org.jetbrains.annotations.ApiStatus;

/**
 * {@link BiomeEditSink} over NeoForge's {@code ModifiableBiomeInfo.BiomeInfo.Builder}.
 *
 * <p>Every method is the builder call the phase used to make inline. Nothing is computed
 * here: the builder already copies the registered biome, and
 * {@code ServerLifecycleHooks#runModifiers} rebuilds every level stem's
 * {@code featuresPerStep} after the modifier pass, so appending to the step lists is the
 * complete operation for added features.
 * @since 3.1.0
 */
@ApiStatus.Internal
public final class NeoForgeBiomeEditSink implements BiomeEditSink {

    private final BiomeGenerationSettingsBuilder generation;
    private final ClimateSettingsBuilder climate;
    private final BiomeSpecialEffectsBuilder effects;
    private final MobSpawnSettingsBuilder spawns;

    public NeoForgeBiomeEditSink(ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        this.generation = builder.getGenerationSettings();
        this.climate = builder.getClimateSettings();
        this.effects = builder.getSpecialEffects();
        this.spawns = builder.getMobSpawnSettings();
    }

    @Override
    public List<Holder<PlacedFeature>> features(GenerationStep.Decoration step) {
        return List.copyOf(this.generation.getFeatures(step));
    }

    @Override
    public void addFeature(GenerationStep.Decoration step, Holder<PlacedFeature> feature) {
        this.generation.addFeature(step, feature);
    }

    @Override
    public int removeCarvers(GenerationStep.Carving step,
                             Predicate<Holder<ConfiguredWorldCarver<?>>> shouldRemove) {
        var carvers = this.generation.getCarvers(step);
        int before = carvers.size();
        carvers.removeIf(shouldRemove);
        return before - carvers.size();
    }

    @Override
    public void addCarver(GenerationStep.Carving step, Holder<ConfiguredWorldCarver<?>> carver) {
        this.generation.getCarvers(step).add(carver);
    }

    @Override
    public void hasPrecipitation(boolean value) {
        this.climate.setHasPrecipitation(value);
    }

    @Override
    public void temperature(float value) {
        this.climate.setTemperature(value);
    }

    @Override
    public void downfall(float value) {
        this.climate.setDownfall(value);
    }

    @Override
    public void skyColor(int rgb) {
        this.effects.skyColor(rgb);
    }

    @Override
    public void fogColor(int rgb) {
        this.effects.fogColor(rgb);
    }

    @Override
    public void waterColor(int rgb) {
        this.effects.waterColor(rgb);
    }

    @Override
    public void waterFogColor(int rgb) {
        this.effects.waterFogColor(rgb);
    }

    @Override
    public void foliageColorOverride(int rgb) {
        this.effects.foliageColorOverride(rgb);
    }

    @Override
    public void grassColorOverride(int rgb) {
        this.effects.grassColorOverride(rgb);
    }

    @Override
    public void grassColorModifier(BiomeSpecialEffects.GrassColorModifier modifier) {
        this.effects.grassColorModifier(modifier);
    }

    @Override
    public void ambientParticle(AmbientParticleSettings particle) {
        this.effects.ambientParticle(particle);
    }

    @Override
    public void ambientLoopSound(Holder<SoundEvent> sound) {
        this.effects.ambientLoopSound(sound);
    }

    @Override
    public void ambientMoodSound(AmbientMoodSettings sound) {
        this.effects.ambientMoodSound(sound);
    }

    @Override
    public void ambientAdditionsSound(AmbientAdditionsSettings sound) {
        this.effects.ambientAdditionsSound(sound);
    }

    @Override
    public void backgroundMusic(Music music) {
        this.effects.backgroundMusic(music);
    }

    @Override
    public void creatureGenerationProbability(float value) {
        this.spawns.creatureGenerationProbability(value);
    }

    @Override
    public void addMobCharge(EntityType<?> type, double charge, double energyBudget) {
        this.spawns.addMobCharge(type, charge, energyBudget);
    }
}
