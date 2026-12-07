package com.kuronami.isekaiapi.examples;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.kuronami.isekaiapi.api.remap.WorldshapeDescriptor;
import com.kuronami.isekaiapi.lifecycle.IsekaiReloadListener;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Gate 4: every shipped example worldshape / layered descriptor decodes through the real codecs,
 * which transitively exercise all five registry-backed extension-point dispatchers. This includes
 * {@code moon_world/worldshape.json}, which deliberately keeps the legacy {@code isekai:} prefix —
 * so a green here is an end-to-end proof of the deprecated-alias path on real content.
 */
class ExamplesDecodeTest {

    private static DynamicOps<JsonElement> ops;
    private static DynamicOps<JsonElement> noiseOps;

    @BeforeAll
    static void boot() {
        Bootstrap.bootStrap();
        // Full vanilla registry set (includes the dynamic biome registry), so applies_to biome
        // tags / keys and block overrides in the examples resolve.
        var vanillaLookup = VanillaRegistries.createLookup();
        ops = RegistryOps.create(JsonOps.INSTANCE, vanillaLookup);
        noiseOps = RegistryOps.create(JsonOps.INSTANCE, densityFallbackLookup(vanillaLookup));
    }

    /**
     * Lookup for noise-settings decoding. Some vanilla density functions
     * ({@code minecraft:overworld/temperature}, {@code vegetation}, {@code vein_*}, ...)
     * are registered by bootstrap code at datapack load, not by data files, so
     * {@code VanillaRegistries.createLookup()} has no entry for them. Fall back to a
     * constant-zero holder for density functions the vanilla lookup lacks, so the
     * <em>shape</em> of the document (required fields, codec dispatch) is still checked
     * end to end. Isekai's own shipped hook functions are inlined with their real
     * content separately (see {@code decodeNoiseSettingsOrFail}), and file-backed
     * vanilla functions resolve for real through the base lookup.
     */
    private static net.minecraft.core.HolderLookup.Provider densityFallbackLookup(
            net.minecraft.core.HolderLookup.Provider vanilla) {
        @SuppressWarnings("unchecked")
        var baseDf = (net.minecraft.core.HolderLookup.RegistryLookup<net.minecraft.world.level.levelgen.DensityFunction>)
                vanilla.lookup(net.minecraft.core.registries.Registries.DENSITY_FUNCTION)
                .orElseThrow(() -> new AssertionError("vanilla density-function lookup missing"));
        net.minecraft.core.HolderLookup.RegistryLookup<net.minecraft.world.level.levelgen.DensityFunction> dfLookup =
                new net.minecraft.core.HolderLookup.RegistryLookup<>() {
                    @Override
                    public java.util.Optional<net.minecraft.core.Holder.Reference<net.minecraft.world.level.levelgen.DensityFunction>> get(
                            net.minecraft.resources.ResourceKey<net.minecraft.world.level.levelgen.DensityFunction> key) {
                        var found = baseDf.get(key);
                        if (found.isPresent()) return found;
                        var fallback = net.minecraft.core.Holder.Reference.createIntrusive(this,
                                net.minecraft.world.level.levelgen.DensityFunctions.constant(0));
                        return java.util.Optional.of(fallback);
                    }

                    @Override
                    public java.util.Optional<net.minecraft.core.HolderSet.Named<net.minecraft.world.level.levelgen.DensityFunction>> get(
                            net.minecraft.tags.TagKey<net.minecraft.world.level.levelgen.DensityFunction> key) {
                        return baseDf.get(key);
                    }

                    @Override
                    public java.util.stream.Stream<net.minecraft.core.Holder.Reference<net.minecraft.world.level.levelgen.DensityFunction>> listElements() {
                        return baseDf.listElements();
                    }

                    @Override
                    public java.util.stream.Stream<net.minecraft.core.HolderSet.Named<net.minecraft.world.level.levelgen.DensityFunction>> listTags() {
                        return baseDf.listTags();
                    }

                    @Override
                    public net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<? extends net.minecraft.world.level.levelgen.DensityFunction>> key() {
                        return net.minecraft.core.registries.Registries.DENSITY_FUNCTION;
                    }

                    @Override
                    public com.mojang.serialization.Lifecycle registryLifecycle() {
                        return baseDf.registryLifecycle();
                    }
                };
        return new net.minecraft.core.HolderLookup.Provider() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> java.util.Optional<? extends net.minecraft.core.HolderLookup.RegistryLookup<T>> lookup(
                    net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<? extends T>> key) {
                if (key.equals(net.minecraft.core.registries.Registries.DENSITY_FUNCTION)) {
                    return java.util.Optional.of(
                            (net.minecraft.core.HolderLookup.RegistryLookup<T>) dfLookup);
                }
                return vanilla.lookup(key);
            }

            @Override
            public java.util.stream.Stream<net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<?>>> listRegistryKeys() {
                return vanilla.listRegistryKeys();
            }
        };
    }

    private static Path examplesDir() {
        // The test run dir varies (moddev may run from a build subdir), so walk up from the
        // working directory looking for the module's examples/ folder (identified by templates/,
        // which is stable across the 1_shape / 2_placement / 3_adaptation reorg).
        Path dir = Path.of("").toAbsolutePath();
        for (Path p = dir; p != null; p = p.getParent()) {
            Path candidate = p.resolve("examples");
            if (Files.isDirectory(candidate.resolve("templates"))) {
                return candidate;
            }
        }
        fail("examples/ dir not found by walking up from " + dir);
        throw new AssertionError("unreachable");
    }

    private static <T> void decodeOrFail(Path file, Codec<T> codec) {
        try {
            JsonElement json = parseLenientJson(file);
            DataResult<T> r = codec.parse(ops, json);
            r.error().ifPresent(err -> fail(file + ": decode error: " + err.message()));
        } catch (IOException e) {
            fail(file + ": " + e.getMessage());
        }
    }

    /** Some templates lead with {@code //} comment lines (not valid JSON); drop them. */
    private static JsonElement parseLenientJson(Path file) throws IOException {
        String text = Files.readString(file);
        int brace = text.indexOf('{');
        if (brace > 0) {
            String head = text.substring(0, brace);
            boolean onlyComments = head.lines().allMatch(l -> {
                String t = l.trim();
                return t.isEmpty() || t.startsWith("//");
            });
            if (onlyComments) {
                text = text.substring(brace);
            }
        }
        return JsonParser.parseString(text);
    }

    private static Path cellRoot() {
        Path dir = Path.of("").toAbsolutePath();
        for (Path p = dir; p != null; p = p.getParent()) {
            if (Files.isDirectory(p.resolve("examples/templates"))
                    && Files.isDirectory(p.resolve("common/src/main/resources/data/isekai_api"))) {
                return p;
            }
        }
        fail("cell root not found by walking up from " + dir);
        throw new AssertionError("unreachable");
    }

    private static List<Path> walkJson(Path root) throws IOException {
        List<Path> out = new ArrayList<>();
        if (!Files.isDirectory(root)) {
            return out;
        }
        try (Stream<Path> walk = Files.walk(root)) {
            walk.filter(Files::isRegularFile)
                .filter(p -> p.toString().endsWith(".json"))
                .forEach(out::add);
        }
        out.sort(null);
        return out;
    }

    @Test void allWorldshapeExamplesDecode() throws IOException {
        List<Path> worldshapes = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(examplesDir())) {
            walk.filter(Files::isRegularFile)
                .filter(p -> p.getFileName().toString().endsWith(".json"))
                .filter(p -> {
                    String s = p.toString().replace('\\', '/');
                    // Worldshape descriptors: files under a .../worldshape/ dir, or the loose
                    // top-level worldshape.json skeletons — but NOT layered_worldshape files.
                    return !s.contains("/layered_worldshape/")
                            && (s.contains("/worldshape/") || p.getFileName().toString().equals("worldshape.json"));
                })
                .forEach(worldshapes::add);
        }
        assertTrue(worldshapes.size() >= 4, "expected several worldshape examples, found " + worldshapes);
        for (Path f : worldshapes) {
            decodeOrFail(f, WorldshapeDescriptor.CODEC);
        }
    }

    @Test void allLayeredExamplesDecode() throws IOException {
        List<Path> layered = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(examplesDir())) {
            walk.filter(Files::isRegularFile)
                .filter(p -> p.toString().replace('\\', '/').contains("/layered_worldshape/"))
                .filter(p -> p.getFileName().toString().endsWith(".json"))
                .forEach(layered::add);
        }
        assertTrue(layered.size() >= 1, "expected at least one layered example, found " + layered);
        for (Path f : layered) {
            decodeOrFail(f, IsekaiReloadListener.LayeredFile.CODEC);
        }
    }

    // ---- Vanilla-codec documents: templates, self-test noise settings, shipped JSON ----
    // These previously rotted silently (the worldshape walk above never touches them):
    // a missing preliminary_surface_level or leftover 1.21.1 keys only surfaced when a
    // user copy-pasted the template into a datapack.

    @Test void noiseSettingsTemplatesAndShippedDecode() throws IOException {
        List<Path> files = new ArrayList<>();
        Path templates = examplesDir().resolve("templates");
        files.add(templates.resolve("minimal_overworld.json"));
        files.add(templates.resolve("noise_settings_skeleton.json"));
        // selftest_7/*/noise_settings.json (e.g. 4_submerged)
        for (Path f : walkJson(examplesDir().resolve("selftest_7"))) {
            if (f.getFileName().toString().equals("noise_settings.json")) {
                files.add(f);
            }
        }
        // Shipped with the mod jar (common resources, data/isekai_api).
        files.addAll(walkJson(cellRoot().resolve(
                "common/src/main/resources/data/isekai_api/worldgen/noise_settings")));
        assertTrue(files.size() >= 4, "expected template + shipped noise_settings, found " + files);
        for (Path f : files) {
            decodeNoiseSettingsOrFail(f);
        }
    }

    /**
     * Noise-settings documents reference density functions by id, and the vanilla-only
     * lookup in {@link #boot()} has no {@code isekai_api:hook/*} entries — in game those
     * resolve to the shipped files under {@code data/isekai_api/worldgen/density_function/}.
     * Inline those shipped documents at the reference sites (the same resolution the
     * registry loader performs) so the rest of the document still decodes for real.
     */
    private void decodeNoiseSettingsOrFail(Path file) throws IOException {
        JsonElement json = inlineShippedDensityFunctions(parseLenientJson(file));
        DataResult<NoiseGeneratorSettings> r = NoiseGeneratorSettings.DIRECT_CODEC.parse(noiseOps, json);
        r.error().ifPresent(err -> fail(file + ": decode error: " + err.message()));
    }

    private JsonElement inlineShippedDensityFunctions(JsonElement node) throws IOException {
        if (node.isJsonPrimitive() && node.getAsJsonPrimitive().isString()) {
            String id = node.getAsString();
            if (id.startsWith("isekai_api:")) {
                Path shipped = cellRoot().resolve("common/src/main/resources/data/isekai_api/worldgen/density_function")
                        .resolve(id.substring("isekai_api:".length()) + ".json");
                if (Files.isRegularFile(shipped)) {
                    return inlineShippedDensityFunctions(parseLenientJson(shipped));
                }
            }
            // minecraft: references resolve through noiseOps (see densityFallbackLookup).
            return node;
        }
        if (node.isJsonArray()) {
            var out = new com.google.gson.JsonArray();
            for (JsonElement e : node.getAsJsonArray()) {
                out.add(inlineShippedDensityFunctions(e));
            }
            return out;
        }
        if (node.isJsonObject()) {
            var out = new com.google.gson.JsonObject();
            for (var entry : node.getAsJsonObject().entrySet()) {
                out.add(entry.getKey(), inlineShippedDensityFunctions(entry.getValue()));
            }
            return out;
        }
        return node;
    }

    @Test void dimensionTypeTemplatesDecode() throws IOException {
        List<Path> files = new ArrayList<>();
        for (Path f : walkJson(examplesDir().resolve("templates"))) {
            if (f.getFileName().toString().startsWith("dimension_type")) {
                files.add(f);
            }
        }
        files.addAll(walkJson(cellRoot().resolve(
                "common/src/main/resources/data/isekai_api/dimension_type")));
        assertTrue(files.size() >= 1, "expected at least the dimension_type template, found " + files);
        for (Path f : files) {
            decodeOrFail(f, DimensionType.DIRECT_CODEC);
        }
    }

    @Test void biomeTemplatesDecode() throws IOException {
        List<Path> files = new ArrayList<>();
        for (Path f : walkJson(examplesDir().resolve("templates"))) {
            if (f.getFileName().toString().startsWith("biome_")) {
                files.add(f);
            }
        }
        files.addAll(walkJson(cellRoot().resolve(
                "common/src/main/resources/data/isekai_api/worldgen/biome")));
        assertTrue(files.size() >= 1, "expected at least the biome template, found " + files);
        for (Path f : files) {
            decodeOrFail(f, Biome.DIRECT_CODEC);
        }
    }

    @Test void shippedDensityFunctionsDecode() throws IOException {
        List<Path> files = walkJson(cellRoot().resolve(
                "common/src/main/resources/data/isekai_api/worldgen/density_function"));
        assertTrue(files.size() >= 1, "expected shipped hook density functions, found " + files);
        for (Path f : files) {
            decodeOrFail(f, DensityFunction.CODEC);
        }
    }

    @Test void examplePackMcmetaUse26Format() throws IOException {
        // 26.1.2 data format is 101 (version.json data_major); pack.mcmeta must say so in
        // min_format/max_format, not the pre-26.1 pack_format. A stale 48 still loads
        // (formats are accepted by range check) but misdeclares the pack's floor.
        List<Path> metas = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(examplesDir())) {
            walk.filter(Files::isRegularFile)
                .filter(p -> p.getFileName().toString().equals("pack.mcmeta"))
                .forEach(metas::add);
        }
        assertTrue(metas.size() >= 8, "expected the 8 example packs, found " + metas);
        for (Path f : metas) {
            JsonElement json = parseLenientJson(f);
            var pack = json.getAsJsonObject().getAsJsonObject("pack");
            assertTrue(pack != null && !pack.has("pack_format"),
                    f + ": still uses pack_format (26.x wants min_format/max_format)");
            assertTrue(pack.has("min_format") && pack.has("max_format"),
                    f + ": missing min_format/max_format");
            assertTrue(pack.get("min_format").getAsInt() == 101
                            && pack.get("max_format").getAsInt() == 101,
                    f + ": expected 26.1.2 data format 101/101, got "
                            + pack.get("min_format") + "/" + pack.get("max_format"));
        }
    }
}
