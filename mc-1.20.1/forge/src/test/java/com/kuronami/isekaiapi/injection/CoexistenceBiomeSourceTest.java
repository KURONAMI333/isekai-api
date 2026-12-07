package com.kuronami.isekaiapi.injection;

import com.kuronami.isekaiapi.api.biomesource.BiomeZone;
import com.kuronami.isekaiapi.api.injection.LoadPredicate;
import com.kuronami.isekaiapi.api.injection.WorldgenInjection;
import com.kuronami.isekaiapi.api.remap.BiomeSelection;
import com.kuronami.isekaiapi.impl.injection.CoexistenceBiomeSource;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Evaluation order of the coexistence wrapper: force beats partial beats
 * full, zones gate partials, and a hit-free position answers the delegate's
 * biome untouched. Holders are stand-alone references keyed by interned
 * {@link ResourceKey}s (the same instances {@code BiomeSelection} compares
 * against), so no registry is needed beyond bootstrap.
 */
class CoexistenceBiomeSourceTest {

    private static final ResourceKey<Biome> PLAINS = biomeKey("minecraft:plains");
    private static final ResourceKey<Biome> DESERT = biomeKey("minecraft:desert");
    private static final ResourceKey<Biome> JUNGLE = biomeKey("minecraft:jungle");
    private static final ResourceKey<Biome> SAVANNA = biomeKey("minecraft:savanna");
    private static final ResourceKey<Biome> CHERRY = biomeKey("minecraft:cherry_grove");

    private static Holder<Biome> plains;
    private static Holder<Biome> desert;
    private static Holder<Biome> jungle;
    private static Holder<Biome> savanna;
    private static Holder<Biome> cherry;

    @BeforeAll
    static void boot() {
        Bootstrap.bootStrap();
        plains = keyed(PLAINS);
        desert = keyed(DESERT);
        jungle = keyed(JUNGLE);
        savanna = keyed(SAVANNA);
        cherry = keyed(CHERRY);
    }

    private static ResourceKey<Biome> biomeKey(String path) {
        return ResourceKey.create(Registries.BIOME, new ResourceLocation(path));
    }

    private static Holder<Biome> keyed(ResourceKey<Biome> key) {
        return Holder.Reference.createStandAlone(null, key);
    }

    private static Optional<Holder<Biome>> resolve(ResourceKey<Biome> key) {
        if (key.equals(PLAINS)) return Optional.of(plains);
        if (key.equals(DESERT)) return Optional.of(desert);
        if (key.equals(JUNGLE)) return Optional.of(jungle);
        if (key.equals(SAVANNA)) return Optional.of(savanna);
        if (key.equals(CHERRY)) return Optional.of(cherry);
        return Optional.empty();
    }

    private static Climate.Sampler sampler() {
        return new Climate.Sampler(null, null, null, null, null, null, List.of());
    }

    private static Map.Entry<ResourceLocation, WorldgenInjection> entry(String id, WorldgenInjection injection) {
        return Map.entry(new ResourceLocation(id), injection);
    }

    private static WorldgenInjection.ForceBiomePlacement force(ResourceKey<Biome> replacement, BiomeZone zone) {
        return new WorldgenInjection.ForceBiomePlacement(
                List.of(Level.OVERWORLD), 0, LoadPredicate.ALWAYS, replacement, zone);
    }

    private static WorldgenInjection.ReplaceBiomePartially partial(
            Set<ResourceKey<Biome>> targets, ResourceKey<Biome> replacement, BiomeZone zone) {
        return new WorldgenInjection.ReplaceBiomePartially(List.of(Level.OVERWORLD), 0,
                LoadPredicate.ALWAYS, BiomeSelection.ofKeys(targets), replacement, zone);
    }

    private static WorldgenInjection.ReplaceBiomeFully fully(
            Set<ResourceKey<Biome>> targets, ResourceKey<Biome> replacement) {
        return new WorldgenInjection.ReplaceBiomeFully(List.of(Level.OVERWORLD), 0,
                LoadPredicate.ALWAYS, BiomeSelection.ofKeys(targets), replacement);
    }

    /** Delegate: plains everywhere, desert from quart x >= 10. Counts calls. */
    private static final class FakeSource extends BiomeSource {
        private int calls;

        @Override
        protected com.mojang.serialization.Codec<? extends net.minecraft.world.level.biome.BiomeSource> codec() {
            throw new UnsupportedOperationException();
        }

        @Override
        protected Stream<Holder<Biome>> collectPossibleBiomes() {
            return Stream.of(plains, desert);
        }

        @Override
        public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ, Climate.Sampler sampler) {
            calls++;
            return quartX >= 10 ? desert : plains;
        }
    }

    @Test
    void noMatchingDeclarationDelegatesUntouched() {
        FakeSource delegate = new FakeSource();
        var source = CoexistenceBiomeSource.fromInjections(delegate, List.of(
                entry("test:partial", partial(Set.of(biomeKey("minecraft:ocean")), JUNGLE, new BiomeZone.Always())),
                entry("test:fully", fully(Set.of(biomeKey("minecraft:taiga")), SAVANNA))),
                CoexistenceBiomeSourceTest::resolve).orElseThrow();
        assertSame(plains, source.getNoiseBiome(0, 0, 0, sampler()));
        assertSame(desert, source.getNoiseBiome(20, 0, 0, sampler()));
        assertEquals(2, delegate.calls, "one delegate sample per position");
    }

    @Test
    void forceBeatsPartialBeatsFully() {
        FakeSource delegate = new FakeSource();
        var source = CoexistenceBiomeSource.fromInjections(delegate, List.of(
                entry("test:fully", fully(Set.of(PLAINS, DESERT), CHERRY)),
                entry("test:partial", partial(Set.of(PLAINS), SAVANNA, new BiomeZone.Always())),
                entry("test:force-above", force(JUNGLE, new BiomeZone.YAbove(64)))),
                CoexistenceBiomeSourceTest::resolve).orElseThrow();

        // Plains at ground level: partial wins over fully.
        assertSame(savanna, source.getNoiseBiome(0, 0, 0, sampler()));
        // Plains above y64: force zone holds there and wins outright.
        assertSame(jungle, source.getNoiseBiome(0, 20, 0, sampler()));
        // Desert: neither force (y0) nor partial (target mismatch) — fully applies.
        assertSame(cherry, source.getNoiseBiome(20, 0, 0, sampler()));
    }

    @Test
    void partialRequiresBothTargetAndZone() {
        FakeSource delegate = new FakeSource();
        var source = CoexistenceBiomeSource.fromInjections(delegate, List.of(
                entry("test:partial", partial(Set.of(PLAINS), SAVANNA, new BiomeZone.YBetween(0, 64)))),
                CoexistenceBiomeSourceTest::resolve).orElseThrow();
        // Inside the height band: replaced.
        assertSame(savanna, source.getNoiseBiome(0, 4, 0, sampler()));
        // Above the band: base answer stands.
        assertSame(plains, source.getNoiseBiome(0, 20, 0, sampler()));
        // In the band but a different base biome: stands.
        assertSame(desert, source.getNoiseBiome(20, 4, 0, sampler()));
    }

    @Test
    void possibleBiomesIsTheUnionAndKeepsDisplacedBiomes() {
        FakeSource delegate = new FakeSource();
        var source = CoexistenceBiomeSource.fromInjections(delegate, List.of(
                entry("test:fully", fully(Set.of(PLAINS), JUNGLE)),
                entry("test:partial", partial(Set.of(DESERT), SAVANNA, new BiomeZone.Always()))),
                CoexistenceBiomeSourceTest::resolve).orElseThrow();
        var possible = source.possibleBiomes();
        assertTrue(possible.contains(plains), "displaced plains stay listed");
        assertTrue(possible.contains(desert));
        assertTrue(possible.contains(jungle));
        assertTrue(possible.contains(savanna));
    }

    @Test
    void unresolvableReplacementSkipsOnlyThatDeclaration() {
        FakeSource delegate = new FakeSource();
        var missing = fully(Set.of(PLAINS), biomeKey("minecraft:not_a_biome"));
        var present = CoexistenceBiomeSource.fromInjections(delegate, List.of(
                entry("test:missing", missing),
                entry("test:present", partial(Set.of(PLAINS), SAVANNA, new BiomeZone.Always()))),
                CoexistenceBiomeSourceTest::resolve).orElseThrow();
        assertSame(savanna, present.getNoiseBiome(0, 0, 0, sampler()));

        var none = CoexistenceBiomeSource.fromInjections(delegate, List.of(
                entry("test:missing", missing)), CoexistenceBiomeSourceTest::resolve);
        assertTrue(none.isEmpty(), "no surviving entry means no wrapper");
    }

    @Test
    void codecIsTheRegisteredInstance() throws Exception {
        // Regression (P3): codec() must return the exact registered KEY_CODEC
        // instance; a fresh CODEC.codec() per call breaks registry encode lookup.
        var source = new CoexistenceBiomeSource(new FakeSource(), List.of());
        var codecMethod = BiomeSource.class.getDeclaredMethod("codec");
        codecMethod.setAccessible(true);
        Object codec = codecMethod.invoke(source);
        assertSame(CoexistenceBiomeSource.KEY_CODEC, codec);
        assertSame(com.kuronami.isekaiapi.biomesource.IsekaiBiomeSources.COEXISTENCE.get(), codec);
    }

    @Test
    void emptyEntryListDelegatesEverywhere() {
        FakeSource delegate = new FakeSource();
        var source = new CoexistenceBiomeSource(delegate, List.of());
        assertSame(plains, source.getNoiseBiome(0, 0, 0, sampler()));
        assertSame(desert, source.getNoiseBiome(20, 0, 0, sampler()));
    }
}
