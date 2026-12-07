package com.kuronami.isekaiapi.platform;

import com.kuronami.isekaiapi.api.remap.CarvingStep;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.attribute.AmbientAdditionsSettings;
import net.minecraft.world.attribute.AmbientMoodSettings;
import net.minecraft.world.attribute.AmbientParticle;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.jetbrains.annotations.ApiStatus;

/**
 * The biome edit surface the worldshape phases are allowed to write through.
 *
 * <p>The phases ({@code AddPhase}, {@code RemovePhase}, {@code ModifyPhase}) own the logic:
 * which features get a guarded copy, which keys a takeover set holds, which atmosphere
 * fields are set. The values they produce have to land somewhere, and "somewhere" is the one
 * thing a loader owns. This interface is that seam. NeoForge backs it with its
 * {@code ModifiableBiomeInfo.BiomeInfo.Builder} ({@code
 * com.kuronami.isekaiapi.platform.neoforge.NeoForgeBiomeEditSink}); a Fabric cell backs it
 * with the vanilla biome generation / effects builders it can reach.
 *
 * <p><b>Why not write {@code BiomeGenerationSettings} directly.</b> The decoration pass reads
 * {@code ChunkGenerator#featuresPerStep}, which is built from the biome's feature steps by
 * {@code FeatureSorter.buildFeaturesPerStep}. NeoForge rebuilds it once after every biome
 * modifier has run ({@code ServerLifecycleHooks#runModifiers} → {@code refreshFeaturesPerStep}),
 * so appending to the builder's step lists is enough there. A replacement path that writes a
 * finished {@code BiomeGenerationSettings} must recompute {@code featuresPerStep} itself or
 * its additions silently never generate. Keeping the seam at "add a feature to step N" lets
 * each loader use the path it already maintains.
 *
 * <p>Method names mirror the loader/vanilla builder calls they replace so the phase code
 * reads as the same sequence it did before the seam.
 * @since 3.1.0
 */
@ApiStatus.Internal
public interface BiomeEditSink {

    /** The features currently in {@code step}, in decoration order. Do not mutate the result. */
    List<Holder<PlacedFeature>> features(GenerationStep.Decoration step);

    /** Append {@code feature} to {@code step}. */
    void addFeature(GenerationStep.Decoration step, Holder<PlacedFeature> feature);

    /**
     * Remove every carver of {@code step} that matches, returning how many entries went away.
     *
     * <p>The predicate is applied loader-side but supplied by the caller: the key test is
     * plain registry logic and belongs with the phase, not with the loader adapter.
     */
    int removeCarvers(CarvingStep step,
                      Predicate<Holder<ConfiguredWorldCarver<?>>> shouldRemove);

    /** Append {@code carver} to the carving step's list. */
    void addCarver(CarvingStep step, Holder<ConfiguredWorldCarver<?>> carver);

    // --- climate settings -----------------------------------------------------------------

    void hasPrecipitation(boolean value);

    void temperature(float value);

    void downfall(float value);

    // --- special effects ------------------------------------------------------------------

    void skyColor(int rgb);

    void fogColor(int rgb);

    void waterColor(int rgb);

    void waterFogColor(int rgb);

    void foliageColorOverride(int rgb);

    void grassColorOverride(int rgb);

    void grassColorModifier(BiomeSpecialEffects.GrassColorModifier modifier);

    void ambientParticle(AmbientParticle particle);

    void ambientLoopSound(Holder<SoundEvent> sound);

    void ambientMoodSound(AmbientMoodSettings sound);

    void ambientAdditionsSound(AmbientAdditionsSettings sound);

    void backgroundMusic(Music music);

    // --- mob spawn settings ----------------------------------------------------------------

    void creatureGenerationProbability(float value);

    void addMobCharge(EntityType<?> type, double charge, double energyBudget);
}
