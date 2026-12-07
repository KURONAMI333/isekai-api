package com.kuronami.isekaiapi.worldgenjson;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.kuronami.isekaiapi.api.remap.WorldshapeDescriptor;
import com.kuronami.isekaiapi.biomemodifier.ApplyWorldshapeRefBiomeModifier;
import com.kuronami.isekaiapi.testbootstrap.TaggedLookup;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * 1.20.1 datapack regression gate: every worldgen JSON shipped in this cell's
 * {@code src/main/resources/data} (plus {@code src/test/resources/data} when present)
 * must decode through the real 1.20.1 codecs under {@link RegistryOps}.
 *
 * <p>The cell was ported from 1.21.1, whose DFU dispatches {@code IntProvider}/
 * {@code FloatProvider} inline beside {@code "type"}; 1.20.1's DFU 6 wraps those
 * providers under {@code "value"}. Files ported verbatim loaded fine in unit tests
 * that never parsed them and only failed when a real server read the datapack.
 * This test decodes the whole set — including Isekai's own feature / placement /
 * density / surface-rule types — in datapack dependency order (configured →
 * placed → noise settings → biome → dimension), registering each entry so the
 * holder references between our own files resolve the way they do in-game.
 * Vanilla references resolve against {@link TaggedLookup} (vanilla registries).
 */
class WorldgenJson1201DecodeTest {

    private static final Set<String> NAMESPACES =
            Set.of("isekai_api", "isekai_verify", "isekai_api_test");

    private static final List<Path> DATA_ROOTS = List.of(
            Path.of("common/src/main/resources/data"),
            Path.of("forge/src/main/resources/data"),
            Path.of("fabric/src/main/resources/data"),
            Path.of("forge/src/test/resources/data"),
            Path.of("common/src/test/resources/data"));

    private static Path cellRoot;

    @BeforeAll
    static void boot() {
        Bootstrap.bootStrap();
        cellRoot = findCellRoot();
    }

    private static Path findCellRoot() {
        Path dir = Path.of("").toAbsolutePath();
        for (Path p = dir; p != null; p = p.getParent()) {
            if (Files.isDirectory(p.resolve("common/src/main/resources/data"))
                    && Files.exists(p.resolve("settings.gradle"))) {
                return p;
            }
        }
        return fail("cell root not found by walking up from " + dir);
    }

    // ------------------------------------------------------------------
    // Registry plumbing: our own MappedRegistries in front of vanilla
    // ------------------------------------------------------------------

    private static final class Registries1 {
        final MappedRegistry<ConfiguredFeature<?, ?>> configured =
                new MappedRegistry<>(Registries.CONFIGURED_FEATURE, Lifecycle.experimental());
        final MappedRegistry<PlacedFeature> placed =
                new MappedRegistry<>(Registries.PLACED_FEATURE, Lifecycle.experimental());
        final MappedRegistry<DensityFunction> density =
                new MappedRegistry<>(Registries.DENSITY_FUNCTION, Lifecycle.experimental());
        final MappedRegistry<NoiseGeneratorSettings> noiseSettings =
                new MappedRegistry<>(Registries.NOISE_SETTINGS, Lifecycle.experimental());
        final MappedRegistry<Biome> biome =
                new MappedRegistry<>(Registries.BIOME, Lifecycle.experimental());
        final MappedRegistry<DimensionType> dimensionType =
                new MappedRegistry<>(Registries.DIMENSION_TYPE, Lifecycle.experimental());
        final MappedRegistry<LevelStem> dimension =
                new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.experimental());

        @SuppressWarnings({"unchecked", "rawtypes"})
        HolderLookup.Provider provider() {
            HolderLookup.Provider base = TaggedLookup.create();
            Map<ResourceKey<? extends Registry<?>>, MappedRegistry<?>> ours = new HashMap<>();
            ours.put(Registries.CONFIGURED_FEATURE, configured);
            ours.put(Registries.PLACED_FEATURE, placed);
            ours.put(Registries.DENSITY_FUNCTION, density);
            ours.put(Registries.NOISE_SETTINGS, noiseSettings);
            ours.put(Registries.BIOME, biome);
            ours.put(Registries.DIMENSION_TYPE, dimensionType);
            ours.put(Registries.LEVEL_STEM, dimension);
            return new HolderLookup.Provider() {
                @Override
                @SuppressWarnings("unchecked")
                public <T> Optional<HolderLookup.RegistryLookup<T>> lookup(
                        ResourceKey<? extends Registry<? extends T>> key) {
                    MappedRegistry<?> mine = ours.get(key);
                    if (mine != null) {
                        HolderLookup.RegistryLookup<T> baseLookup =
                                (HolderLookup.RegistryLookup<T>) base.lookup(key).orElse(null);
                        return Optional.of(registryLookup(key, (MappedRegistry) mine, baseLookup));
                    }
                    return base.lookup(key);
                }
            };
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static <T> HolderLookup.RegistryLookup<T> registryLookup(
                ResourceKey<? extends Registry<? extends T>> key, MappedRegistry<T> reg,
                HolderLookup.RegistryLookup<T> baseLookup) {
            return new HolderLookup.RegistryLookup<T>() {
                @Override
                public ResourceKey<? extends Registry<? extends T>> key() {
                    return key;
                }

                @Override
                public Lifecycle registryLifecycle() {
                    return Lifecycle.experimental();
                }

                @Override
                public Optional<Holder.Reference<T>> get(ResourceKey<T> k) {
                    Optional<Holder.Reference<T>> found = reg.getHolder(k);
                    if (found.isPresent()) {
                        return found;
                    }
                    if (baseLookup != null) {
                        found = baseLookup.get(k);
                        if (found.isPresent()) {
                            return found;
                        }
                    }
                    // Vanilla datapack entries (configured features, density
                    // functions) are not materialized by createLookup(); the
                    // vanilla jar's own files are not this test's subject, so
                    // synthesize a standalone holder for minecraft: keys only.
                    // Our own namespaces stay strict: a typo'd reference to a
                    // cell file still fails here.
                    if ("minecraft".equals(k.location().getNamespace())) {
                        Holder.Reference<T> ref = Holder.Reference.createStandAlone(
                                new net.minecraft.core.HolderOwner<T>() {}, k);
                        return Optional.of(ref);
                    }
                    return found;
                }

                @Override
                public Optional<HolderSet.Named<T>> get(TagKey<T> k) {
                    return reg.getTag(k);
                }

                @Override
                public Stream<HolderSet.Named<T>> listTags() {
                    return reg.getTags().map(p -> p.getSecond());
                }

                @Override
                @SuppressWarnings({"unchecked", "rawtypes"})
                public Stream<Holder.Reference<T>> listElements() {
                    return reg.keySet().stream().map(loc -> {
                        ResourceKey<T> k = (ResourceKey<T>) ResourceKey.create((ResourceKey) key, loc);
                        return reg.getHolder(k).orElseThrow();
                    });
                }
            };
        }
    }

    // ------------------------------------------------------------------
    // File inventory
    // ------------------------------------------------------------------

    private record Entry(Path file, String registryPath, String category) {}

    private static List<Entry> inventory(List<String> failures) throws IOException {
        List<Entry> out = new ArrayList<>();
        for (Path rootRel : DATA_ROOTS) {
            Path root = cellRoot.resolve(rootRel);
            if (!Files.isDirectory(root)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(root)) {
                walk.filter(p -> p.getFileName().toString().endsWith(".json"))
                        .sorted()
                        .forEach(p -> {
                            Path rel = root.relativize(p);
                            String ns = rel.getName(0).toString();
                            if (!NAMESPACES.contains(ns)) {
                                return;
                            }
                            out.add(classify(p, cellRoot.relativize(p), ns, rel, failures));
                        });
            }
        }
        out.removeIf(e -> e == null);
        return out;
    }

    private static Entry classify(Path file, Path display, String ns, Path relToData,
                                  List<String> failures) {
        String rest = relToData.toString().substring(ns.length() + 1);
        String[][] rules = {
                {"worldgen/configured_feature/", "configured"},
                {"worldgen/placed_feature/", "placed"},
                {"worldgen/density_function/", "density"},
                {"worldgen/noise_settings/", "noise_settings"},
                {"worldgen/biome/", "biome"},
                {"dimension_type/", "dimension_type"},
                {"dimension/", "dimension"},
                {"isekai/worldshape/", "worldshape"},
                {"forge/biome_modifier/", "biome_modifier"},
                {"tags/", "tag"},
        };
        for (String[] rule : rules) {
            if (rest.startsWith(rule[0])) {
                String sub = rest.substring(rule[0].length());
                if (sub.endsWith(".json")) {
                    sub = sub.substring(0, sub.length() - ".json".length());
                }
                return new Entry(file, ns + ":" + sub, rule[1]);
            }
        }
        failures.add(display + ": unclassified data JSON (no codec category)");
        return null;
    }

    private static JsonElement readJson(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file));
    }

    private static <T> T decode(String display, Codec<T> codec,
                                net.minecraft.resources.RegistryOps<JsonElement> ops,
                                JsonElement json) {
        return codec.parse(ops, json)
                .getOrThrow(true, msg -> {
                    throw new AssertionError(display + " did not decode: " + msg);
                });
    }

    // ------------------------------------------------------------------
    // The sweep
    // ------------------------------------------------------------------

    @Test
    void everyCellWorldgenJsonDecodesOn1201() throws IOException {
        List<String> failures = new ArrayList<>();
        List<Entry> entries = inventory(failures);
        assertTrue(!entries.isEmpty(), "no cell data JSONs found under " + cellRoot);

        Registries1 regs = new Registries1();
        var ops = RegistryOps.create(JsonOps.INSTANCE, regs.provider());
        Map<String, Integer> counts = new HashMap<>();

        // dimension_type first: nothing references it during decode, but keep
        // datapack order so failures surface at their real source.
        for (Entry e : byCategory(entries, "dimension_type")) {
            run(failures, e, () -> {
                DimensionType v = decode(display(e), DimensionType.DIRECT_CODEC, ops, readJson(e.file()));
                regs.dimensionType.register(key(Registries.DIMENSION_TYPE, e.registryPath()), v,
                        Lifecycle.stable());
            }, counts);
        }
        for (Entry e : byCategory(entries, "configured")) {
            run(failures, e, () -> {
                ConfiguredFeature<?, ?> v = decode(display(e), ConfiguredFeature.DIRECT_CODEC, ops,
                        readJson(e.file()));
                regs.configured.register(key(Registries.CONFIGURED_FEATURE, e.registryPath()), v,
                        Lifecycle.stable());
            }, counts);
        }
        for (Entry e : byCategory(entries, "density")) {
            run(failures, e, () -> {
                DensityFunction v = decode(display(e), DensityFunction.DIRECT_CODEC, ops,
                        readJson(e.file()));
                regs.density.register(key(Registries.DENSITY_FUNCTION, e.registryPath()), v,
                        Lifecycle.stable());
            }, counts);
        }
        for (Entry e : byCategory(entries, "placed")) {
            run(failures, e, () -> {
                PlacedFeature v = decode(display(e), PlacedFeature.DIRECT_CODEC, ops, readJson(e.file()));
                regs.placed.register(key(Registries.PLACED_FEATURE, e.registryPath()), v,
                        Lifecycle.stable());
            }, counts);
        }
        for (Entry e : byCategory(entries, "noise_settings")) {
            run(failures, e, () -> {
                NoiseGeneratorSettings v = decode(display(e), NoiseGeneratorSettings.DIRECT_CODEC,
                        ops, readJson(e.file()));
                regs.noiseSettings.register(key(Registries.NOISE_SETTINGS, e.registryPath()), v,
                        Lifecycle.stable());
            }, counts);
        }
        for (Entry e : byCategory(entries, "biome")) {
            run(failures, e, () -> {
                Biome v = decode(display(e), Biome.DIRECT_CODEC, ops, readJson(e.file()));
                regs.biome.register(key(Registries.BIOME, e.registryPath()), v, Lifecycle.stable());
            }, counts);
        }
        for (Entry e : byCategory(entries, "dimension")) {
            run(failures, e, () -> {
                LevelStem v = decode(display(e), LevelStem.CODEC, ops, readJson(e.file()));
                regs.dimension.register(key(Registries.LEVEL_STEM, e.registryPath()), v,
                        Lifecycle.stable());
            }, counts);
        }
        for (Entry e : byCategory(entries, "worldshape")) {
            run(failures, e, () -> decode(display(e), WorldshapeDescriptor.CODEC, ops,
                    readJson(e.file())), counts);
        }
        for (Entry e : byCategory(entries, "biome_modifier")) {
            run(failures, e, () -> {
                JsonElement json = readJson(e.file());
                String type = json.getAsJsonObject().has("type")
                        ? json.getAsJsonObject().get("type").getAsString() : null;
                if (!"isekai_api:apply_worldshape_ref".equals(type)) {
                    throw new AssertionError(display(e) + ": unsupported biome modifier type " + type);
                }
                decode(display(e), ApplyWorldshapeRefBiomeModifier.MAP_CODEC.codec(), ops, json);
            }, counts);
        }
        for (Entry e : byCategory(entries, "tag")) {
            run(failures, e, () -> {
                JsonElement json = readJson(e.file());
                if (!json.isJsonObject() || !json.getAsJsonObject().has("values")) {
                    throw new AssertionError(display(e) + ": tag JSON without values array");
                }
            }, counts);
        }

        assertTrue(failures.isEmpty(),
                () -> failures.size() + " cell JSON(s) failed 1.20.1 decode:\n- "
                        + String.join("\n- ", failures));

        assertTrue(counts.getOrDefault("configured", 0) >= 18,
                "configured_feature count regressed: " + counts);
        assertTrue(counts.getOrDefault("placed", 0) >= 32,
                "placed_feature count regressed: " + counts);
        assertTrue(counts.getOrDefault("density", 0) >= 3,
                "density_function count regressed: " + counts);
        assertTrue(counts.getOrDefault("noise_settings", 0) >= 5,
                "noise_settings count regressed: " + counts);
        assertTrue(counts.getOrDefault("biome", 0) >= 12,
                "biome count regressed: " + counts);
        assertTrue(counts.getOrDefault("dimension_type", 0) >= 1,
                "dimension_type count regressed: " + counts);
        assertTrue(counts.getOrDefault("dimension", 0) >= 4,
                "dimension count regressed: " + counts);
        assertTrue(counts.getOrDefault("worldshape", 0) >= 2,
                "worldshape count regressed: " + counts);
        assertTrue(counts.getOrDefault("biome_modifier", 0) >= 2,
                "biome_modifier count regressed: " + counts);
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static void run(List<String> failures, Entry e, ThrowingRunnable r,
                            Map<String, Integer> counts) {
        try {
            r.run();
            counts.merge(e.category(), 1, Integer::sum);
        } catch (Throwable t) {
            String msg = t.getMessage() != null ? t.getMessage() : t.toString();
            failures.add(display(e) + ": " + msg);
        }
    }

    private static List<Entry> byCategory(List<Entry> entries, String category) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries) {
            if (e.category().equals(category)) {
                out.add(e);
            }
        }
        return out;
    }

    private static String display(Entry e) {
        return cellRoot.relativize(e.file()).toString();
    }

    @SuppressWarnings("unchecked")
    private static <T> ResourceKey<T> key(ResourceKey<? extends Registry<T>> registry, String id) {
        return (ResourceKey<T>) ResourceKey.create(registry, new ResourceLocation(id));
    }
}
