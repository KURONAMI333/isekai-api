package com.kuronami.isekaiapi.injection;

import com.kuronami.isekaiapi.api.injection.WorldgenInjection;
import com.kuronami.isekaiapi.impl.injection.BiomePointsApplier;
import com.kuronami.isekaiapi.network.AtmosphereSyncPayload;
import com.kuronami.isekaiapi.platform.IsekaiPlatform;
import com.kuronami.isekaiapi.platform.IsekaiPlatforms;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Climate-point application: the row-list merge + RTree rebuild (pure logic),
 * the non-multi-noise skip, and the TerraBlender safety skip. The in-place
 * list mutation itself needs the mixin accessors and is covered end-to-end
 * by the GameTest against a real registry.
 */
class BiomePointsApplierTest {

    @BeforeAll
    static void boot() {
        Bootstrap.bootStrap();
    }

    @BeforeEach
    void freshRows() {
        BiomePointsApplier.clearApplied();
    }

    @AfterEach
    void clean() {
        IsekaiPlatforms.reset();
        BiomePointsApplier.clearApplied();
    }

    private static Biome biome() {
        return new Biome.BiomeBuilder()
                .temperature(0.8f)
                .downfall(0.4f)
                .specialEffects(new BiomeSpecialEffects.Builder()
                        .waterColor(0x112233)
                        .build())
                .setAttribute(net.minecraft.world.attribute.EnvironmentAttributes.WATER_FOG_COLOR, net.minecraft.util.ARGB.vector3fFromRGB24(0x112233))
                .setAttribute(net.minecraft.world.attribute.EnvironmentAttributes.FOG_COLOR, net.minecraft.util.ARGB.vector3fFromRGB24(0x112233))
                .setAttribute(net.minecraft.world.attribute.EnvironmentAttributes.SKY_COLOR, net.minecraft.util.ARGB.vector3fFromRGB24(0x112233))
                .mobSpawnSettings(MobSpawnSettings.EMPTY)
                .generationSettings(BiomeGenerationSettings.EMPTY)
                .build();
    }

    private static Climate.ParameterPoint point(float temperature) {
        return new Climate.ParameterPoint(
                Climate.Parameter.point(temperature),
                Climate.Parameter.point(0.0f),
                Climate.Parameter.point(0.0f),
                Climate.Parameter.point(0.0f),
                Climate.Parameter.point(0.0f),
                Climate.Parameter.point(0.0f),
                0L);
    }

    private static final class FixedBiomeSource extends BiomeSource {
        @Override
        protected MapCodec<? extends BiomeSource> codec() {
            throw new UnsupportedOperationException();
        }

        @Override
        protected Stream<Holder<Biome>> collectPossibleBiomes() {
            return Stream.empty();
        }

        @Override
        public net.minecraft.world.level.biome.NoiseBiomeResolver createResolver(Climate.Sampler sampler) {
            return (x, y, z) -> { throw new UnsupportedOperationException(); };
        }
        private Holder<Biome> unusedGetNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
            throw new UnsupportedOperationException();
        }
    }

    private static HolderGetter<Biome> lookupOf(Holder<Biome> holder) {
        return new HolderGetter<>() {
            @Override
            public Optional<Holder.Reference<Biome>> get(ResourceKey<Biome> key) {
                return Optional.empty();
            }

            @Override
            public Optional<net.minecraft.core.HolderSet.Named<Biome>> get(
                    net.minecraft.tags.TagKey<Biome> key) {
                return Optional.empty();
            }
        };
    }

    private static void installLoadedMods(Set<String> loaded) {
        IsekaiPlatforms.set(new IsekaiPlatform() {
            @Override
            public @Nullable MinecraftServer currentServer() {
                return null;
            }

            @Override
            public boolean isModLoaded(String modId) {
                return loaded.contains(modId);
            }

            @Override
            public boolean isClientDist() {
                return false;
            }

            @Override
            public void sendAtmosphereSync(ServerPlayer player, AtmosphereSyncPayload payload) {
            }
        });
    }

    @Test
    void expandedListFindsTheAddedPointThroughTheRebuiltIndex() {
        Holder<Biome> plains = Holder.direct(biome());
        Holder<Biome> jungle = Holder.direct(biome());
        var existing = List.of(Pair.of(point(-1.0f), plains));
        var additions = List.of(Pair.of(point(1.0f), jungle));

        var merged = BiomePointsApplier.expandValues(existing, additions);
        assertEquals(2, merged.size());

        var rebuilt = new Climate.ParameterList<>(merged);
        // Exact hits at both rows come back through the RTree index.
        var atJungle = new Climate.TargetPoint(
                Climate.quantizeCoord(1.0f), Climate.quantizeCoord(0.0f), Climate.quantizeCoord(0.0f),
                Climate.quantizeCoord(0.0f), Climate.quantizeCoord(0.0f), Climate.quantizeCoord(0.0f));
        var atPlains = new Climate.TargetPoint(
                Climate.quantizeCoord(-1.0f), Climate.quantizeCoord(0.0f), Climate.quantizeCoord(0.0f),
                Climate.quantizeCoord(0.0f), Climate.quantizeCoord(0.0f), Climate.quantizeCoord(0.0f));
        assertSame(jungle, rebuilt.findValue(atJungle));
        assertSame(plains, rebuilt.findValue(atPlains));
        // The RTree path agrees with brute force over the same rows.
        assertEquals(rebuilt.findValueBruteForce(atJungle), rebuilt.findValue(atJungle));
    }

    @Test
    void expandValuesSkipsRowsAlreadyPresent() {
        Holder<Biome> plains = Holder.direct(biome());
        var row = Pair.of(point(0.0f), plains);
        var merged = BiomePointsApplier.expandValues(List.of(row), List.of(row, row));
        assertEquals(1, merged.size());
    }

    @Test
    void nonMultiNoiseSourceIsSkippedWithoutThrowing() {
        var entry = new WorldgenInjection.AddBiomePoints.ClimatePointEntry(
                point(0.0f),
                ResourceKey.create(Registries.BIOME, Identifier.parse("minecraft:jungle")));
        boolean applied = BiomePointsApplier.apply(
                new FixedBiomeSource(), List.of(entry), lookupOf(Holder.direct(biome())));
        assertFalse(applied);
    }

    @Test
    void terrablenderPresenceSkipsEvenAMultiNoiseSource() {
        installLoadedMods(Set.of("terrablender"));
        Holder<Biome> plains = Holder.direct(biome());
        var source = MultiNoiseBiomeSource.createFromList(
                new Climate.ParameterList<>(List.of(Pair.of(point(0.0f), plains))));
        var entry = new WorldgenInjection.AddBiomePoints.ClimatePointEntry(
                point(1.0f),
                ResourceKey.create(Registries.BIOME, Identifier.parse("minecraft:jungle")));
        boolean applied = BiomePointsApplier.apply(source, List.of(entry), lookupOf(plains));
        assertFalse(applied);
        // And the table is untouched: still exactly one row answering.
        assertSame(plains, source.getNoiseBiome(new Climate.TargetPoint(0, 0, 0, 0, 0, 0)));
    }

    @Test
    void emptyPointsApplyNothing() {
        assertFalse(BiomePointsApplier.apply(new FixedBiomeSource(), List.of(), lookupOf(Holder.direct(biome()))));
        assertTrue(true);
    }
}
