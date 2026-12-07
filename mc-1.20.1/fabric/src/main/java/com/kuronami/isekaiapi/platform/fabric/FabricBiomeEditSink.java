package com.kuronami.isekaiapi.platform.fabric;

import com.kuronami.isekaiapi.fabric.mixin.BiomeAccessor;
import com.kuronami.isekaiapi.fabric.mixin.MobSpawnSettingsAccessor;
import com.kuronami.isekaiapi.platform.BiomeEditSink;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.AmbientAdditionsSettings;
import net.minecraft.world.level.biome.AmbientMoodSettings;
import net.minecraft.world.level.biome.AmbientParticleSettings;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.EnumMap;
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
        final Map<GenerationStep.Carving, List<Holder<ConfiguredWorldCarver<?>>>> carvers =
                new EnumMap<>(GenerationStep.Carving.class);
        final List<List<Holder<PlacedFeature>>> features = new ArrayList<>();
        boolean generationDirty;

        boolean hasPrecipitation;
        float temperature;
        float downfall;
        Biome.TemperatureModifier temperatureModifier;
        boolean climateDirty;

        BiomeSpecialEffects.Builder effects;
        boolean effectsDirty;

        float creatureProbability;
        Map<MobCategory, net.minecraft.util.random.WeightedRandomList<MobSpawnSettings.SpawnerData>> spawners;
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
        for (GenerationStep.Carving step : GenerationStep.Carving.values()) {
            var holders = new ArrayList<Holder<ConfiguredWorldCarver<?>>>();
            generation.getCarvers(step).forEach(holders::add);
            if (!holders.isEmpty()) b.carvers.put(step, holders);
        }

        var climate = access.isekai$climateSettings();
        b.hasPrecipitation = climate.hasPrecipitation();
        b.temperature = climate.temperature();
        b.downfall = climate.downfall();
        b.temperatureModifier = climate.temperatureModifier();

        BiomeSpecialEffects fx = access.isekai$specialEffects();
        var builder = new BiomeSpecialEffects.Builder();
        builder.fogColor(fx.getFogColor())
                .waterColor(fx.getWaterColor())
                .waterFogColor(fx.getWaterFogColor())
                .skyColor(fx.getSkyColor())
                .grassColorModifier(fx.getGrassColorModifier());
        fx.getFoliageColorOverride().ifPresent(builder::foliageColorOverride);
        fx.getGrassColorOverride().ifPresent(builder::grassColorOverride);
        fx.getAmbientParticleSettings().ifPresent(builder::ambientParticle);
        fx.getAmbientLoopSoundEvent().ifPresent(builder::ambientLoopSound);
        fx.getAmbientMoodSettings().ifPresent(builder::ambientMoodSound);
        fx.getAmbientAdditionsSettings().ifPresent(builder::ambientAdditionsSound);
        fx.getBackgroundMusic().ifPresent(builder::backgroundMusic);
        b.effects = builder;

        MobSpawnSettings mob = access.isekai$mobSettings();
        b.creatureProbability = mob.getCreatureProbability();
        var mobAccess = (MobSpawnSettingsAccessor) mob;
        b.spawners = new LinkedHashMap<>(mobAccess.isekai$spawners());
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
    public int removeCarvers(GenerationStep.Carving step,
                             Predicate<Holder<ConfiguredWorldCarver<?>>> shouldRemove) {
        var b = buffer();
        var list = b.carvers.get(step);
        if (list == null) return 0;
        int before = list.size();
        list.removeIf(shouldRemove);
        int removed = before - list.size();
        if (removed > 0) b.generationDirty = true;
        return removed;
    }

    @Override
    public void addCarver(GenerationStep.Carving step, Holder<ConfiguredWorldCarver<?>> carver) {
        var b = buffer();
        b.carvers.computeIfAbsent(step, ignored -> new ArrayList<>()).add(carver);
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
        b.effects.skyColor(rgb);
        b.effectsDirty = true;
    }

    @Override
    public void fogColor(int rgb) {
        var b = buffer();
        b.effects.fogColor(rgb);
        b.effectsDirty = true;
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
        b.effects.waterFogColor(rgb);
        b.effectsDirty = true;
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
    public void ambientParticle(AmbientParticleSettings particle) {
        var b = buffer();
        b.effects.ambientParticle(particle);
        b.effectsDirty = true;
    }

    @Override
    public void ambientLoopSound(Holder<SoundEvent> sound) {
        var b = buffer();
        b.effects.ambientLoopSound(sound);
        b.effectsDirty = true;
    }

    @Override
    public void ambientMoodSound(AmbientMoodSettings sound) {
        var b = buffer();
        b.effects.ambientMoodSound(sound);
        b.effectsDirty = true;
    }

    @Override
    public void ambientAdditionsSound(AmbientAdditionsSettings sound) {
        var b = buffer();
        b.effects.ambientAdditionsSound(sound);
        b.effectsDirty = true;
    }

    @Override
    public void backgroundMusic(Music music) {
        var b = buffer();
        b.effects.backgroundMusic(music);
        b.effectsDirty = true;
    }

    @Override
    public void creatureGenerationProbability(float value) {
        var b = buffer();
        b.creatureProbability = value;
        b.mobDirty = true;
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
            Map<GenerationStep.Carving, HolderSet<ConfiguredWorldCarver<?>>> carvers =
                    new EnumMap<>(GenerationStep.Carving.class);
            b.carvers.forEach((step, list) -> {
                if (!list.isEmpty()) carvers.put(step, HolderSet.direct(list));
            });
            List<HolderSet<PlacedFeature>> features = new ArrayList<>(b.features.size());
            for (var list : b.features) {
                features.add(list.isEmpty() ? HolderSet.direct(java.util.List.of()) : HolderSet.direct(list));
            }
            access.isekai$setGenerationSettings(new BiomeGenerationSettings(carvers, features));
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

        if (b.mobDirty) {
            access.isekai$setMobSettings(new MobSpawnSettings(b.creatureProbability, b.spawners, b.costs));
            changed = true;
        }

        return changed;
    }
}
