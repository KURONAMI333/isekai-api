package com.kuronami.isekaiapi.platform.neoforge;

import com.kuronami.isekaiapi.api.remap.CarvingStep;

import com.kuronami.isekaiapi.platform.BiomeEditSink;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.attribute.AmbientAdditionsSettings;
import net.minecraft.world.attribute.AmbientMoodSettings;
import net.minecraft.world.attribute.AmbientParticle;
import net.minecraft.world.attribute.AmbientSounds;
import net.minecraft.world.attribute.BackgroundMusic;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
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
    private final net.neoforged.neoforge.common.world.EnvironmentAttributeMapBuilder attributes;

    public NeoForgeBiomeEditSink(ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        this.generation = builder.getGenerationSettings();
        this.climate = builder.getClimateSettings();
        this.effects = builder.getSpecialEffects();
        this.spawns = builder.getMobSpawnSettings();
        this.attributes = builder.getAttributes();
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
    public int removeCarvers(CarvingStep step,
                             Predicate<Holder<WorldCarver>> shouldRemove) {
        var carvers = this.generation.getCarvers();
        int before = carvers.size();
        carvers.removeIf(shouldRemove);
        return before - carvers.size();
    }

    @Override
    public void addCarver(CarvingStep step, Holder<WorldCarver> carver) {
        this.generation.getCarvers().add(carver);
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
        // 26.3: sky/fog colours are entries of the biome's environment attribute
        // map, reachable through the builder's getAttributes() (26.2 had no such
        // accessor, so the 26.2 cell no-ops these). Mirrors FabricBiomeEditSink.
        this.attributes.set(EnvironmentAttributes.SKY_COLOR,
                net.minecraft.util.ARGB.vector3fFromRGB24(rgb));
    }

    @Override
    public void fogColor(int rgb) {
        this.attributes.set(EnvironmentAttributes.FOG_COLOR,
                net.minecraft.util.ARGB.vector3fFromRGB24(rgb));
    }

    @Override
    public void waterColor(int rgb) {
        this.effects.waterColor(rgb);
    }

    @Override
    public void waterFogColor(int rgb) {
        this.attributes.set(EnvironmentAttributes.WATER_FOG_COLOR,
                net.minecraft.util.ARGB.vector3fFromRGB24(rgb));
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
    public void ambientParticle(AmbientParticle particle) {
        this.attributes.set(EnvironmentAttributes.AMBIENT_PARTICLES, List.of(particle));
    }

    @Override
    public void ambientLoopSound(Holder<SoundEvent> sound) {
        var current = this.attributes.build()
                .applyModifier(EnvironmentAttributes.AMBIENT_SOUNDS, AmbientSounds.EMPTY);
        this.attributes.set(EnvironmentAttributes.AMBIENT_SOUNDS,
                new AmbientSounds(java.util.Optional.of(sound), current.mood(), current.additions()));
    }

    @Override
    public void ambientMoodSound(AmbientMoodSettings sound) {
        var current = this.attributes.build()
                .applyModifier(EnvironmentAttributes.AMBIENT_SOUNDS, AmbientSounds.EMPTY);
        this.attributes.set(EnvironmentAttributes.AMBIENT_SOUNDS,
                new AmbientSounds(current.loop(), java.util.Optional.of(sound), current.additions()));
    }

    @Override
    public void ambientAdditionsSound(AmbientAdditionsSettings sound) {
        var current = this.attributes.build()
                .applyModifier(EnvironmentAttributes.AMBIENT_SOUNDS, AmbientSounds.EMPTY);
        this.attributes.set(EnvironmentAttributes.AMBIENT_SOUNDS,
                new AmbientSounds(current.loop(), current.mood(), List.of(sound)));
    }

    @Override
    public void backgroundMusic(Music music) {
        this.attributes.set(EnvironmentAttributes.BACKGROUND_MUSIC, new BackgroundMusic(music));
    }

    @Override
    public void creatureGenerationProbability(float value) {
        // 26.3: the creature generation probability is its own environment
        // attribute, no longer a field of the spawn settings.
        this.attributes.set(
                net.minecraft.world.attribute.EnvironmentAttributes.CREATURE_WORLD_GEN_SPAWN_PROBABILITY,
                value);
    }

    @Override
    public void addMobCharge(EntityType<?> type, double charge, double energyBudget) {
        // MobSpawnSettings.Builder.addMobSpawnCost(type, charge, energyBudget): it
        // forwards (2nd, 1st) into MobSpawnCost(energyBudget, charge), so the
        // builder's first cost argument is the charge.
        this.spawns.addMobSpawnCost(type, charge, energyBudget);
    }
}
