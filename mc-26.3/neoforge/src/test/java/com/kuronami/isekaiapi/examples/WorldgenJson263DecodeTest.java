package com.kuronami.isekaiapi.examples;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import com.kuronami.isekaiapi.api.remap.WorldshapeDescriptor;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.neoforged.neoforge.common.world.BiomeModifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.StringReader;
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
 * 26.3 datapack regression gate (port of the 1.20.1 cell's WorldgenJson decode test):
 * every worldgen JSON shipped in this cell's {@code src/main/resources/data} and every
 * worldgen JSON under {@code examples/} (datapack trees, {@code templates/}, and the
 * {@code selftest_7} noise settings) must decode through the real 26.3 codecs under
 * {@link RegistryOps}, in datapack dependency order (density function → feature →
 * placed feature → noise settings → biome → dimension type → dimension → biome
 * modifier), registering each entry so holder references between our own files resolve
 * the way they do in-game. Vanilla references resolve against the vanilla world lookup.
 *
 * <p>Review P5 found the shipped templates in the pre-26.3 shape (15-key noise router
 * without {@code chunk_surface_level}, {@code surface_rule}, {@code {"Name": ...}}
 * block states, biome {@code effects.sky_color} / top-level {@code spawners}) while the
 * existing {@code ExamplesDecodeTest} only pushed worldshape/layered descriptors through
 * a codec — so nothing caught files a user copying them into a datapack would fail to
 * load. This sweep is the gate that keeps that from recurring: templates included.
 */
class WorldgenJson263DecodeTest {

    private static final Set<String> NAMESPACES =
            Set.of("isekai_api", "isekai_verify", "isekai_api_test", "isekai_example");

    /** 26.3 data pack major format (examples ship pack.mcmeta at this format). */
    private static final int EXPECTED_PACK_FORMAT = 121;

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

    private static final class Registries263 {
        final MappedRegistry<Feature> feature =
                new MappedRegistry<>(Registries.FEATURE, Lifecycle.experimental());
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
            HolderLookup.Provider base = VanillaRegistries.createWorldLookup();
            Map<ResourceKey<? extends Registry<?>>, MappedRegistry<?>> ours = new HashMap<>();
            ours.put(Registries.FEATURE, feature);
            ours.put(Registries.PLACED_FEATURE, placed);
            ours.put(Registries.DENSITY_FUNCTION, density);
            ours.put(Registries.NOISE_SETTINGS, noiseSettings);
            ours.put(Registries.BIOME, biome);
            ours.put(Registries.DIMENSION_TYPE, dimensionType);
            ours.put(Registries.LEVEL_STEM, dimension);
            return new HolderLookup.Provider() {
                @Override
                public Stream<ResourceKey<? extends Registry<?>>> listRegistryKeys() {
                    return base.listRegistryKeys();
                }

                @Override
                @SuppressWarnings("unchecked")
                public <T> Optional<? extends HolderLookup.RegistryLookup<T>> lookup(
                        ResourceKey<? extends Registry<? extends T>> key) {
                    MappedRegistry<?> mine = ours.get(key);
                    if (mine != null) {
                        HolderLookup.RegistryLookup<T> baseLookup =
                                (HolderLookup.RegistryLookup<T>) base.lookup((ResourceKey) key).orElse(null);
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
                    Optional<Holder.Reference<T>> found = reg.get(k);
                    if (found.isPresent()) {
                        return found;
                    }
                    if (baseLookup != null) {
                        found = baseLookup.get(k);
                        if (found.isPresent()) {
                            return found;
                        }
                    }
                    return Optional.empty();
                }

                @Override
                public Optional<HolderSet.Named<T>> get(TagKey<T> k) {
                    var ours = reg.get(k);
                    if (ours.isPresent()) {
                        return ours;
                    }
                    return baseLookup != null ? baseLookup.get(k) : ours;
                }

                @Override
                public Stream<HolderSet.Named<T>> listTags() {
                    return reg.getTags();
                }

                @Override
                public Stream<Holder.Reference<T>> listElements() {
                    return reg.listElements();
                }
            };
        }
    }

    // ------------------------------------------------------------------
    // File inventory
    // ------------------------------------------------------------------

    private record Entry(Path file, String display, String registryId, String category) {}

    /** Map a path under data/<ns>/ to a category, or null when not a worldgen entry. */
    private static String categoryOf(String rest) {
        String[][] rules = {
                {"worldgen/density_function/", "density"},
                {"worldgen/feature/", "feature"},
                {"worldgen/placed_feature/", "placed"},
                {"worldgen/noise_settings/", "noise_settings"},
                {"worldgen/biome/", "biome"},
                {"dimension_type/", "dimension_type"},
                {"dimension/", "dimension"},
                {"isekai/worldshape/", "worldshape"},
                {"neoforge/biome_modifier/", "biome_modifier"},
                {"tags/", "tag"},
        };
        for (String[] rule : rules) {
            if (rest.startsWith(rule[0])) {
                return rule[1];
            }
        }
        return null;
    }

    private static String idOf(String ns, String rest, String category) {
        String sub = rest.substring(rest.indexOf('/') + 1);
        // strip the category prefix directory + .json
        String[] rules = {
                "worldgen/density_function/", "worldgen/feature/", "worldgen/placed_feature/",
                "worldgen/noise_settings/", "worldgen/biome/", "dimension_type/", "dimension/",
                "isekai/worldshape/", "neoforge/biome_modifier/", "tags/",
        };
        for (String prefix : rules) {
            if (sub.startsWith(prefix)) {
                sub = sub.substring(prefix.length());
                break;
            }
        }
        if (sub.endsWith(".json")) {
            sub = sub.substring(0, sub.length() - ".json".length());
        }
        return ns + ":" + sub;
    }

    /** Datapack-JSON inventory for one data/ root (only known namespaces). */
    private static void collectDataRoot(Path dataRoot, List<Entry> out, List<String> skipped)
            throws IOException {
        if (!Files.isDirectory(dataRoot)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dataRoot)) {
            walk.filter(p -> p.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .forEach(p -> {
                        Path rel = dataRoot.relativize(p);
                        String ns = rel.getName(0).toString();
                        if (!NAMESPACES.contains(ns)) {
                            return;
                        }
                        String rest = rel.toString().replace('\\', '/');
                        String category = categoryOf(rest.substring(ns.length() + 1));
                        if (category == null) {
                            skipped.add(cellRoot.relativize(p) + " (not a worldgen category)");
                            return;
                        }
                        out.add(new Entry(p, cellRoot.relativize(p).toString(),
                                idOf(ns, rest, category), category));
                    });
        }
    }

    /** Lenient parse, mirroring the datapack loader (comments allowed in templates). */
    private static JsonElement readJson(Path file) throws IOException {
        String text = Files.readString(file);
        JsonReader reader = new JsonReader(new StringReader(text));
        reader.setLenient(true);
        return JsonParser.parseReader(reader);
    }

    private static <T> T decode(String display, Codec<T> codec,
                                RegistryOps<JsonElement> ops, JsonElement json) {
        DataResult<T> result = codec.parse(ops, json);
        return result.getOrThrow(msg -> new AssertionError(display + " did not decode: " + msg));
    }

    private static ResourceKey<DimensionType> dimTypeKey(String id) {
        return ResourceKey.create(Registries.DIMENSION_TYPE, Identifier.parse(id));
    }

    // ------------------------------------------------------------------
    // The sweeps
    // ------------------------------------------------------------------

    @Test
    void everyShippedAndExampleWorldgenJsonDecodesOn263() throws IOException {
        List<Entry> shipped = new ArrayList<>();
        List<Entry> examples = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        collectDataRoot(cellRoot.resolve("common/src/main/resources/data"), shipped, skipped);
        collectDataRoot(cellRoot.resolve("neoforge/src/main/resources/data"), shipped, skipped);
        collectDataRoot(cellRoot.resolve("fabric/src/main/resources/data"), shipped, skipped);
        collectExamples(examples, skipped);
        assertTrue(!shipped.isEmpty(), "no shipped data JSONs found under " + cellRoot);
        assertTrue(!examples.isEmpty(), "no example data JSONs found under " + cellRoot);

        List<String> failures = new ArrayList<>();
        Registries263 regs = new Registries263();
        var ops = RegistryOps.create(JsonOps.INSTANCE, regs.provider());
        Map<String, Integer> counts = new HashMap<>();

        // Shipped first, in dependency order, registering as we go; examples then
        // decode against the combined registries (they reference shipped ids such
        // as isekai_api:hook/final_density and vanilla entries).
        for (String category : List.of("density", "feature", "placed", "noise_settings",
                "biome", "dimension_type", "dimension", "biome_modifier", "worldshape", "tag")) {
            for (Entry e : shipped) {
                if (e.category().equals(category)) {
                    run(failures, counts, e, () -> decodeAndRegister(e, ops, regs, true));
                }
            }
            for (Entry e : examples) {
                if (e.category().equals(category)) {
                    run(failures, counts, e, () -> decodeAndRegister(e, ops, regs, false));
                }
            }
        }
        assertTrue(failures.isEmpty(),
                () -> {
                    StringBuilder sb = new StringBuilder("worldgen JSON decode failures:\n");
                    failures.forEach(f -> sb.append(" - ").append(f).append('\n'));
                    sb.append("counts: ").append(counts);
                    sb.append("\nskipped (non-worldgen): ").append(skipped.size());
                    return sb.toString();
                });
    }

    @Test
    void templatesAndSelftestNoiseSettingsDecodeOn263() throws IOException {
        // Templates live outside datapack trees; classify by file name.
        Path templates = cellRoot.resolve("examples/templates");
        List<Entry> templ = new ArrayList<>();
        templ.add(new Entry(templates.resolve("minimal_overworld.json"),
                "examples/templates/minimal_overworld.json", "isekai_api:template_minimal", "noise_settings"));
        templ.add(new Entry(templates.resolve("noise_settings_skeleton.json"),
                "examples/templates/noise_settings_skeleton.json", "isekai_api:template_skeleton", "noise_settings"));
        templ.add(new Entry(templates.resolve("biome_overworld_like.json"),
                "examples/templates/biome_overworld_like.json", "isekai_api:template_biome", "biome"));
        templ.add(new Entry(templates.resolve("dimension_type_overworld_like.json"),
                "examples/templates/dimension_type_overworld_like.json", "isekai_api:template_dim_type", "dimension_type"));
        try (Stream<Path> walk = Files.walk(cellRoot.resolve("examples/selftest_7"))) {
            walk.filter(p -> p.getFileName().toString().equals("noise_settings.json"))
                    .sorted()
                    .forEach(p -> templ.add(new Entry(p,
                            cellRoot.relativize(p).toString(), "isekai_api:selftest_" + p.getParent().getFileName(),
                            "noise_settings")));
        }
        assertTrue(templ.size() >= 5, "template inventory too small: " + templ);

        List<String> failures = new ArrayList<>();
        Registries263 regs = new Registries263();
        var ops = RegistryOps.create(JsonOps.INSTANCE, regs.provider());
        Map<String, Integer> counts = new HashMap<>();
        // Shipped density functions first so template router references resolve.
        List<Entry> shippedDensity = new ArrayList<>();
        collectDataRoot(cellRoot.resolve("common/src/main/resources/data"), shippedDensity, new ArrayList<>());
        collectDataRoot(cellRoot.resolve("neoforge/src/main/resources/data"), shippedDensity, new ArrayList<>());
        for (Entry e : shippedDensity) {
            if (e.category().equals("density")) {
                run(failures, counts, e, () -> decodeAndRegister(e, ops, regs, true));
            }
        }
        // dimension_type before noise_settings is unnecessary (no cross-refs), but
        // keep datapack order.
        for (String category : List.of("dimension_type", "biome", "noise_settings")) {
            for (Entry e : templ) {
                if (e.category().equals(category)) {
                    run(failures, counts, e, () -> decodeAndRegister(e, ops, regs, false));
                }
            }
        }
        assertTrue(failures.isEmpty(),
                () -> "template decode failures: " + failures + " counts=" + counts);
    }

    @Test
    void examplePackMcmetaFormatsMatch263() throws IOException {
        List<String> failures = new ArrayList<>();
        int checked = 0;
        try (Stream<Path> walk = Files.walk(cellRoot.resolve("examples"))) {
            for (Path p : (Iterable<Path>) walk.filter(
                    f -> f.getFileName().toString().equals("pack.mcmeta"))::iterator) {
                checked++;
                JsonObject pack = readJson(p).getAsJsonObject();
                JsonObject packData = pack.has("pack") ? pack.getAsJsonObject("pack") : null;
                if (packData == null || !packData.has("min_format")) {
                    failures.add(cellRoot.relativize(p) + ": no pack.min_format");
                    continue;
                }
                int format = packData.get("min_format").getAsInt();
                if (format != EXPECTED_PACK_FORMAT) {
                    failures.add(cellRoot.relativize(p) + ": min_format=" + format
                            + ", expected " + EXPECTED_PACK_FORMAT);
                }
            }
        }
        assertTrue(checked > 0, "no example pack.mcmeta found");
        assertTrue(failures.isEmpty(), () -> "pack.mcmeta failures: " + failures);
    }

    // ------------------------------------------------------------------

    private static void collectExamples(List<Entry> out, List<String> skipped) throws IOException {
        Path examples = cellRoot.resolve("examples");
        try (Stream<Path> walk = Files.walk(examples)) {
            List<Path> dataRoots = walk
                    .filter(p -> p.getFileName().toString().equals("data") && Files.isDirectory(p))
                    .toList();
            for (Path root : dataRoots) {
                // 4_wood/ is the 1.21.1 WoodSet example: its blocks are declared by the
                // example mod class, and WoodSet is not part of the 26.3 cell, so its
                // JSONs reference blocks that do not exist here. Excluded on purpose
                // (see examples/README.md); everything else under examples/ is swept.
                if (root.toString().replace('\\', '/').contains("/examples/4_wood/")) {
                    skipped.add(cellRoot.relativize(root)
                            + " (4_wood WoodSet example — 1.21.1 content, blocks absent in 26.3)");
                    continue;
                }
                collectDataRoot(root, out, skipped);
            }
        }
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static void run(List<String> failures, Map<String, Integer> counts, Entry e,
                            ThrowingRunnable r) {
        try {
            r.run();
            counts.merge(e.category(), 1, Integer::sum);
        } catch (Throwable t) {
            failures.add(e.display() + " [" + e.category() + "]: " + t.getMessage());
        }
    }

    private static void decodeAndRegister(Entry e, RegistryOps<JsonElement> ops,
                                          Registries263 regs, boolean register) throws IOException {
        JsonElement json = readJson(e.file());
        switch (e.category()) {
            case "density" -> {
                DensityFunction v = decode(e.display(), DensityFunction.CODEC, ops, json);
                if (register) {
                    regs.density.register(
                            ResourceKey.create(Registries.DENSITY_FUNCTION, Identifier.parse(e.registryId())),
                            v, RegistrationInfo.BUILT_IN);
                }
            }
            case "feature" -> {
                Feature v = decode(e.display(), Feature.DIRECT_CODEC, ops, json);
                if (register) {
                    regs.feature.register(
                            ResourceKey.create(Registries.FEATURE, Identifier.parse(e.registryId())),
                            v, RegistrationInfo.BUILT_IN);
                }
            }
            case "placed" -> {
                PlacedFeature v = decode(e.display(), PlacedFeature.DIRECT_CODEC, ops, json);
                if (register) {
                    regs.placed.register(
                            ResourceKey.create(Registries.PLACED_FEATURE, Identifier.parse(e.registryId())),
                            v, RegistrationInfo.BUILT_IN);
                }
            }
            case "noise_settings" -> {
                NoiseGeneratorSettings v = decode(e.display(), NoiseGeneratorSettings.DIRECT_CODEC, ops, json);
                if (register) {
                    regs.noiseSettings.register(
                            ResourceKey.create(Registries.NOISE_SETTINGS, Identifier.parse(e.registryId())),
                            v, RegistrationInfo.BUILT_IN);
                }
            }
            case "biome" -> {
                Biome v = decode(e.display(), Biome.DIRECT_CODEC, ops, json);
                if (register) {
                    regs.biome.register(
                            ResourceKey.create(Registries.BIOME, Identifier.parse(e.registryId())),
                            v, RegistrationInfo.BUILT_IN);
                }
            }
            case "dimension_type" -> {
                DimensionType v = decode(e.display(), DimensionType.DIRECT_CODEC, ops, json);
                if (register) {
                    regs.dimensionType.register(dimTypeKey(e.registryId()), v, RegistrationInfo.BUILT_IN);
                }
            }
            case "dimension" -> {
                LevelStem v = decode(e.display(), LevelStem.CODEC, ops, json);
                if (register) {
                    regs.dimension.register(
                            ResourceKey.create(Registries.LEVEL_STEM, Identifier.parse(e.registryId())),
                            v, RegistrationInfo.BUILT_IN);
                }
            }
            case "biome_modifier" -> decode(e.display(), BiomeModifier.DIRECT_CODEC, ops, json);
            case "worldshape" -> decode(e.display(), WorldshapeDescriptor.CODEC, ops, json);
            case "tag" -> {
                // No tag codec of its own; a lenient parse at least proves the file
                // is well-formed JSON with the expected shape.
                if (!json.isJsonObject() || !json.getAsJsonObject().has("values")) {
                    throw new AssertionError(e.display() + ": tag JSON without values");
                }
            }
            default -> throw new AssertionError("unhandled category " + e.category());
        }
    }
}
