package com.kuronami.isekaiapi.biomemodifier.phase;

import com.kuronami.isekaiapi.api.predicate.SpatialPredicate;
import com.kuronami.isekaiapi.api.query.HeightDistribution;
import com.kuronami.isekaiapi.api.query.VerticalRange;
import com.kuronami.isekaiapi.api.remap.AtmosphereOverride;
import com.kuronami.isekaiapi.api.remap.RemapStrategy;
import com.kuronami.isekaiapi.api.remap.SurfaceAnchor;
import com.kuronami.isekaiapi.api.remap.WorldshapeDescriptor;
import com.kuronami.isekaiapi.impl.CarverScope;
import com.kuronami.isekaiapi.platform.BiomeEditSink;
import com.kuronami.isekaiapi.platform.IsekaiPlatforms;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.AmbientAdditionsSettings;
import net.minecraft.world.level.biome.AmbientMoodSettings;
import net.minecraft.world.level.biome.AmbientParticleSettings;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The worldshape phases write only through {@link BiomeEditSink} and ask the platform for the
 * server, so both seams are exercised here with a recording sink and no running game:
 * <ul>
 *   <li>REMOVE with no server falls back to the builder edit, and the key match happens in the
 *       phase (the sink is handed the predicate).</li>
 *   <li>MODIFY writes only the atmosphere fields the descriptor sets.</li>
 *   <li>ADD needs the registry, so with no server it must touch nothing.</li>
 * </ul>
 */
class PhaseSeamTest {

    private static final HolderOwner<ConfiguredWorldCarver<?>> CARVER_OWNER = new HolderOwner<>() {};
    private static final ResourceKey<Level> DIM =
            ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse("isekai_test:dim"));
    private static final ResourceKey<Biome> PLAINS =
            ResourceKey.create(Registries.BIOME, ResourceLocation.parse("minecraft:plains"));
    private static final ResourceKey<ConfiguredWorldCarver<?>> CAVE =
            ResourceKey.create(Registries.CONFIGURED_CARVER, ResourceLocation.parse("minecraft:cave"));
    private static final ResourceKey<ConfiguredWorldCarver<?>> CANYON =
            ResourceKey.create(Registries.CONFIGURED_CARVER, ResourceLocation.parse("minecraft:canyon"));

    @AfterEach
    void clean() {
        IsekaiPlatforms.reset();
        CarverScope.clearAll();
    }

    @Test
    void removeFallsBackToSinkWhenNoDimensionHookExists() {
        IsekaiPlatforms.reset();  // no server → CarverScope.hookable() is false

        RecordingSink sink = new RecordingSink();
        sink.carvers(GenerationStep.Carving.AIR, CAVE, CANYON);

        RemovePhase.excludedCarvers(
                base().exclusions(new WorldshapeDescriptor.Exclusions(
                        Set.of(), Set.of(), Set.of(CAVE), Set.of())).build(),
                PLAINS, sink);

        assertEquals(List.of(CANYON), sink.keys(GenerationStep.Carving.AIR),
                "only the excluded key leaves the carving step");
    }

    @Test
    void removeLeavesTheBiomeAloneWithoutABiomeKey() {
        RecordingSink sink = new RecordingSink();
        sink.carvers(GenerationStep.Carving.AIR, CAVE);

        RemovePhase.excludedCarvers(
                base().exclusions(new WorldshapeDescriptor.Exclusions(
                        Set.of(), Set.of(), Set.of(CAVE), Set.of())).build(),
                null, sink);

        assertEquals(List.of(CAVE), sink.keys(GenerationStep.Carving.AIR),
                "a null biome key leaves the biome alone");
    }

    @Test
    void modifyWritesOnlyTheFieldsTheDescriptorSets() {
        RecordingSink sink = new RecordingSink();

        ModifyPhase.atmosphereOverride(base()
                .atmosphere(new AtmosphereOverride(
                        Optional.empty(), Optional.empty(), Optional.empty(),
                        Optional.of(0x112233), Optional.empty(), Optional.empty(),
                        Optional.empty(), Optional.empty(), Optional.empty(),
                        AtmosphereOverride.EffectsExtras.EMPTY, Optional.empty(), Map.of()))
                .build(), sink);

        assertEquals(0x112233, sink.skyColor);
        assertNull(sink.fogColor, "unset fields must not be written");
        assertNull(sink.waterColor);
    }

    @Test
    void modifyLeavesEverythingAloneForANoOpAtmosphere() {
        RecordingSink sink = new RecordingSink();

        ModifyPhase.atmosphereOverride(base().build(), sink);

        assertTrue(sink.writes.isEmpty(), "no-op atmosphere writes nothing");
    }

    @Test
    void addTouchesNothingWithoutAServer() {
        IsekaiPlatforms.reset();  // registry access needs a server; fallback answers null

        RecordingSink sink = new RecordingSink();
        ResourceKey<PlacedFeature> feature =
                ResourceKey.create(Registries.PLACED_FEATURE, ResourceLocation.parse("minecraft:ore_dirt"));

        AddPhase.additionalFeatures(base()
                .additions(new WorldshapeDescriptor.Additions(
                        List.of(new WorldshapeDescriptor.AdditionalFeature(
                                feature, GenerationStep.Decoration.UNDERGROUND_ORES)),
                        List.of(), List.of()))
                .build(), sink);

        assertTrue(sink.addedFeatures.isEmpty(), "no server means no registry, so nothing is added");
    }

    private static WorldshapeDescriptor.Builder base() {
        return WorldshapeDescriptor.builder()
                .dimension(DIM)
                .playableRange(new VerticalRange(-64, 320, HeightDistribution.UNIFORM))
                .surfaceAnchor(new SurfaceAnchor.WorldSurface())
                .oreStrategy(new RemapStrategy.Identity())
                .structureStrategy(new RemapStrategy.Identity())
                .mobSpawnStrategy(new RemapStrategy.Identity())
                .defaultStructurePredicate(new SpatialPredicate.Always());
    }

    /** Records every call; carvers are held as real keyed holders so the predicate can match. */
    private static final class RecordingSink implements BiomeEditSink {

        private final Map<GenerationStep.Carving, List<Holder<ConfiguredWorldCarver<?>>>> carvers =
                new EnumMap<>(GenerationStep.Carving.class);
        private final List<Holder<PlacedFeature>> addedFeatures = new ArrayList<>();
        private final List<String> writes = new ArrayList<>();
        private Integer skyColor;
        private Integer fogColor;
        private Integer waterColor;

        void carvers(GenerationStep.Carving step, ResourceKey<ConfiguredWorldCarver<?>>... keys) {
            var list = carvers.computeIfAbsent(step, s -> new ArrayList<>());
            for (var key : keys) {
                list.add(Holder.Reference.createStandAlone(CARVER_OWNER, key));
            }
        }

        List<ResourceKey<ConfiguredWorldCarver<?>>> keys(GenerationStep.Carving step) {
            return carvers.getOrDefault(step, List.of()).stream()
                    .map(h -> h.unwrapKey().orElseThrow())
                    .toList();
        }

        @Override
        public List<Holder<PlacedFeature>> features(GenerationStep.Decoration step) {
            return List.of();
        }

        @Override
        public void addFeature(GenerationStep.Decoration step, Holder<PlacedFeature> feature) {
            addedFeatures.add(feature);
        }

        @Override
        public int removeCarvers(GenerationStep.Carving step,
                                 Predicate<Holder<ConfiguredWorldCarver<?>>> shouldRemove) {
            var list = carvers.computeIfAbsent(step, s -> new ArrayList<>());
            int before = list.size();
            list.removeIf(shouldRemove);
            return before - list.size();
        }

        @Override
        public void addCarver(GenerationStep.Carving step, Holder<ConfiguredWorldCarver<?>> carver) {
            carvers.computeIfAbsent(step, s -> new ArrayList<>()).add(carver);
        }

        @Override
        public void hasPrecipitation(boolean value) { writes.add("hasPrecipitation"); }

        @Override
        public void temperature(float value) { writes.add("temperature"); }

        @Override
        public void downfall(float value) { writes.add("downfall"); }

        @Override
        public void skyColor(int rgb) { skyColor = rgb; writes.add("skyColor"); }

        @Override
        public void fogColor(int rgb) { fogColor = rgb; writes.add("fogColor"); }

        @Override
        public void waterColor(int rgb) { waterColor = rgb; writes.add("waterColor"); }

        @Override
        public void waterFogColor(int rgb) { writes.add("waterFogColor"); }

        @Override
        public void foliageColorOverride(int rgb) { writes.add("foliageColor"); }

        @Override
        public void grassColorOverride(int rgb) { writes.add("grassColor"); }

        @Override
        public void grassColorModifier(BiomeSpecialEffects.GrassColorModifier modifier) {
            writes.add("grassColorModifier");
        }

        @Override
        public void ambientParticle(AmbientParticleSettings particle) { writes.add("ambientParticle"); }

        @Override
        public void ambientLoopSound(Holder<SoundEvent> sound) { writes.add("ambientLoopSound"); }

        @Override
        public void ambientMoodSound(AmbientMoodSettings sound) { writes.add("ambientMoodSound"); }

        @Override
        public void ambientAdditionsSound(AmbientAdditionsSettings sound) {
            writes.add("ambientAdditionsSound");
        }

        @Override
        public void backgroundMusic(Music music) { writes.add("backgroundMusic"); }

        @Override
        public void creatureGenerationProbability(float value) {
            writes.add("creatureGenerationProbability");
        }

        @Override
        public void addMobCharge(EntityType<?> type, double charge, double energyBudget) {
            writes.add("mobCharge");
        }
    }
}
