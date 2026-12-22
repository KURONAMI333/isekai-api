package com.kuronami.isekaiapi.platform.fabric;

import com.kuronami.isekaiapi.api.remap.CarvingStep;

import com.kuronami.isekaiapi.fabric.mixin.BiomeAccessor;
import com.kuronami.isekaiapi.fabric.mixin.MobSpawnSettingsAccessor;
import com.kuronami.isekaiapi.platform.BiomeEditSink;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.attribute.AmbientAdditionsSettings;
import net.minecraft.world.attribute.AmbientMoodSettings;
import net.minecraft.world.attribute.AmbientParticle;
import net.minecraft.world.attribute.AmbientSounds;
import net.minecraft.world.attribute.BackgroundMusic;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * {@link BiomeEditSink} over one registered {@link Biome} instance.
 *
 * <p>On NeoForge the sink wraps a builder that already copied the registered
 * biome, so appending is the whole edit. A Fabric biome is a mutable singleton
 * with immutable bundle objects, so this sink keeps working copies instead:
 * seeded lazily from the biome's current bundles on first use, mutated by the
 * phase calls, and written back by {@link #flush()} — aspect by aspect, and only
 * the aspects a phase actually touched. A biome no phase changed is never
 * rewritten, which keeps its object identity (and every scope/cache keyed on
 * its settings instance) stable.
 *
 * <p>26.x split the old {@code BiomeSpecialEffects} colour/sound fields: water,
 * foliage and grass colours stay on the effects bundle, while sky/fog/water-fog
 * colours, ambient particles/sounds and background music are entries of the
 * biome's {@link EnvironmentAttributeMap}. The sink mirrors that split.
 *
 * <p>{@link #flush()} returns whether anything was written; the runner uses it
 * to decide whether the generators' {@code featuresPerStep} needs a rebuild.
 * @since 3.1.0
 */
@ApiStatus.Internal
public final class FabricBiomeEditSink implements BiomeEditSink {

    private final Biome biome;

    private Buffer buffer;

    public FabricBiomeEditSink(Biome biome) {
        this.biome = biome;
    }

    /** Working copies of one biome's bundles, plus per-aspect dirty flags. */
    private static final class Buffer {
        final List<Holder<WorldCarver>> carvers = new ArrayList<>();
        final List<List<Holder<PlacedFeature>>> features = new ArrayList<>();
        boolean generationDirty;

        boolean hasPrecipitation;
        float temperature;
        float downfall;
        Biome.TemperatureModifier temperatureModifier;
        boolean climateDirty;

        BiomeSpecialEffects.Builder effects;
        boolean effectsDirty;

        EnvironmentAttributeMap.Builder attributes;
        boolean attributesDirty;

        Map<MobCategory, net.minecraft.util.random.WeightedList<MobSpawnSettings.SpawnerData>> spawners;
        Map<EntityType<?>, MobSpawnSettings.MobSpawnCost> costs;
        boolean mobDirty;
    }

    private Buffer buffer() {
        if (buffer == null) buffer = seed();
        return buffer;
    }

    private Buffer seed() {
        var access = (BiomeAccessor) (Object) biome;
        var b = new Buffer();

        BiomeGenerationSettings generation = access.isekai$generationSettings();
        var perStep = generation.features();
        for (int i = 0; i < GenerationStep.Decoration.values().length; i++) {
            var holders = new ArrayList<Holder<PlacedFeature>>();
            if (i < perStep.size()) perStep.get(i).forEach(holders::add);
            b.features.add(holders);
        }
        generation.getCarvers().forEach(b.carvers::add);

        var climate = access.isekai$climateSettings();
        b.hasPrecipitation = climate.hasPrecipitation();
        b.temperature = climate.temperature();
        b.downfall = climate.downfall();
        b.temperatureModifier = climate.temperatureModifier();

        BiomeSpecialEffects fx = access.isekai$specialEffects();
        var builder = new BiomeSpecialEffects.Builder();
        builder.waterColor(fx.waterColor())
                .grassColorModifier(fx.grassColorModifier());
        fx.foliageColorOverride().ifPresent(builder::foliageColorOverride);
        fx.dryFoliageColorOverride().ifPresent(builder::dryFoliageColorOverride);
        fx.grassColorOverride().ifPresent(builder::grassColorOverride);
        b.effects = builder;

        b.attributes = EnvironmentAttributeMap.builder().putAll(biome.getAttributes());

        var mobAttribute = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var mobEntry = biome.getAttributes().get(mobAttribute);
        MobSpawnSettings mob = mobEntry == null ? MobSpawnSettings.EMPTY
                : mobEntry.applyModifier(mobAttribute.defaultValue());
        var mobAccess = (MobSpawnSettingsAccessor) mob;
        b.spawners = new LinkedHashMap<>(mobAccess.isekai$spawnsByCategory());
        b.costs = new LinkedHashMap<>(mobAccess.isekai$mobSpawnCosts());
        return b;
    }

    @Override
    public List<Holder<PlacedFeature>> features(GenerationStep.Decoration step) {
        return List.copyOf(buffer().features.get(step.ordinal()));
    }

    @Override
    public void addFeature(GenerationStep.Decoration step, Holder<PlacedFeature> feature) {
        var b = buffer();
        b.features.get(step.ordinal()).add(feature);
        b.generationDirty = true;
    }

    @Override
    public int removeCarvers(CarvingStep step,
                             Predicate<Holder<WorldCarver>> shouldRemove) {
        var b = buffer();
        int before = b.carvers.size();
        b.carvers.removeIf(shouldRemove);
        int removed = before - b.carvers.size();
        if (removed > 0) b.generationDirty = true;
        return removed;
    }

    @Override
    public void addCarver(CarvingStep step, Holder<WorldCarver> carver) {
        var b = buffer();
        b.carvers.add(carver);
        b.generationDirty = true;
    }

    @Override
    public void hasPrecipitation(boolean value) {
        var b = buffer();
        b.hasPrecipitation = value;
        b.climateDirty = true;
    }

    @Override
    public void temperature(float value) {
        var b = buffer();
        b.temperature = value;
        b.climateDirty = true;
    }

    @Override
    public void downfall(float value) {
        var b = buffer();
        b.downfall = value;
        b.climateDirty = true;
    }

    @Override
    public void skyColor(int rgb) {
        var b = buffer();
        b.attributes.set(EnvironmentAttributes.SKY_COLOR, net.minecraft.util.ARGB.vector3fFromRGB24(rgb));
        b.attributesDirty = true;
    }

    @Override
    public void fogColor(int rgb) {
        var b = buffer();
        b.attributes.set(EnvironmentAttributes.FOG_COLOR, net.minecraft.util.ARGB.vector3fFromRGB24(rgb));
        b.attributesDirty = true;
    }

    @Override
    public void waterColor(int rgb) {
        var b = buffer();
        b.effects.waterColor(rgb);
        b.effectsDirty = true;
    }

    @Override
    public void waterFogColor(int rgb) {
        var b = buffer();
        b.attributes.set(EnvironmentAttributes.WATER_FOG_COLOR, net.minecraft.util.ARGB.vector3fFromRGB24(rgb));
        b.attributesDirty = true;
    }

    @Override
    public void foliageColorOverride(int rgb) {
        var b = buffer();
        b.effects.foliageColorOverride(rgb);
        b.effectsDirty = true;
    }

    @Override
    public void grassColorOverride(int rgb) {
        var b = buffer();
        b.effects.grassColorOverride(rgb);
        b.effectsDirty = true;
    }

    @Override
    public void grassColorModifier(BiomeSpecialEffects.GrassColorModifier modifier) {
        var b = buffer();
        b.effects.grassColorModifier(modifier);
        b.effectsDirty = true;
    }

    @Override
    public void ambientParticle(AmbientParticle particle) {
        var b = buffer();
        b.attributes.set(EnvironmentAttributes.AMBIENT_PARTICLES, List.of(particle));
        b.attributesDirty = true;
    }

    @Override
    public void ambientLoopSound(Holder<SoundEvent> sound) {
        var b = buffer();
        var current = b.attributes.build().applyModifier(EnvironmentAttributes.AMBIENT_SOUNDS, AmbientSounds.EMPTY);
        b.attributes.set(EnvironmentAttributes.AMBIENT_SOUNDS,
                new AmbientSounds(java.util.Optional.of(sound), current.mood(), current.additions()));
        b.attributesDirty = true;
    }

    @Override
    public void ambientMoodSound(AmbientMoodSettings sound) {
        var b = buffer();
        var current = b.attributes.build().applyModifier(EnvironmentAttributes.AMBIENT_SOUNDS, AmbientSounds.EMPTY);
        b.attributes.set(EnvironmentAttributes.AMBIENT_SOUNDS,
                new AmbientSounds(current.loop(), java.util.Optional.of(sound), current.additions()));
        b.attributesDirty = true;
    }

    @Override
    public void ambientAdditionsSound(AmbientAdditionsSettings sound) {
        var b = buffer();
        var current = b.attributes.build().applyModifier(EnvironmentAttributes.AMBIENT_SOUNDS, AmbientSounds.EMPTY);
        b.attributes.set(EnvironmentAttributes.AMBIENT_SOUNDS,
                new AmbientSounds(current.loop(), current.mood(), List.of(sound)));
        b.attributesDirty = true;
    }

    @Override
    public void backgroundMusic(Music music) {
        var b = buffer();
        b.attributes.set(EnvironmentAttributes.BACKGROUND_MUSIC, new BackgroundMusic(music));
        b.attributesDirty = true;
    }

    @Override
    public void creatureGenerationProbability(float value) {
        var b = buffer();
        b.attributes.set(EnvironmentAttributes.CREATURE_WORLD_GEN_SPAWN_PROBABILITY, value);
        b.attributesDirty = true;
    }

    @Override
    public void addMobCharge(EntityType<?> type, double charge, double energyBudget) {
        var b = buffer();
        b.costs.put(type, new MobSpawnSettings.MobSpawnCost(energyBudget, charge));
        b.mobDirty = true;
    }

    /**
     * Write the touched aspects back into the biome. Returns {@code true} when at
     * least one bundle was replaced; an untouched buffer writes nothing.
     */
    public boolean flush() {
        if (buffer == null) return false;
        var b = buffer;
        var access = (BiomeAccessor) (Object) biome;
        boolean changed = false;

        if (b.generationDirty) {
            List<HolderSet<PlacedFeature>> features = new ArrayList<>(b.features.size());
            for (var list : b.features) {
                features.add(list.isEmpty() ? HolderSet.empty() : HolderSet.direct(list));
            }
            access.isekai$setGenerationSettings(new BiomeGenerationSettings(
                    b.carvers.isEmpty() ? HolderSet.empty() : HolderSet.direct(b.carvers), features));
            changed = true;
        }

        if (b.climateDirty) {
            access.isekai$setClimateSettings(new Biome.ClimateSettings(
                    b.hasPrecipitation, b.temperature, b.temperatureModifier, b.downfall));
            changed = true;
        }

        if (b.effectsDirty) {
            access.isekai$setSpecialEffects(b.effects.build());
            changed = true;
        }

        if (b.attributesDirty) {
            access.isekai$setAttributes(b.attributes.build());
            changed = true;
        }

        if (b.mobDirty) {
            var mobBuilder = new MobSpawnSettings.Builder();
            b.spawners.forEach(mobBuilder::addAllSpawns);
            mobBuilder.addAllCosts(b.costs);
            b.attributes.set(EnvironmentAttributes.NATURAL_MOB_SPAWNS, mobBuilder.build());
            access.isekai$setAttributes(b.attributes.build());
            changed = true;
        }

        return changed;
    }
}
