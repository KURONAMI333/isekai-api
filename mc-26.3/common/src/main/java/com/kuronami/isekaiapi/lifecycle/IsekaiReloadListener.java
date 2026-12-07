package com.kuronami.isekaiapi.lifecycle;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.Isekai;
import com.kuronami.isekaiapi.api.remap.LayeredDescriptor;
import com.kuronami.isekaiapi.api.remap.Scope;
import com.kuronami.isekaiapi.api.remap.WorldshapeDescriptor;
import com.kuronami.isekaiapi.impl.IsekaiRemapImpl;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jetbrains.annotations.ApiStatus;

/**
 * Loads {@code data/<ns>/isekai/worldshape/*.json} on every datapack reload and invokes
 * {@link com.kuronami.isekaiapi.api.remap.IsekaiRemap#declareWorldshape} for each entry.
 *
 * <p>Reload model:
 * <ul>
 *   <li>On every reload, previously-JSON-declared worldshapes are removed for the
 *       dimensions appearing in the new pack (via {@code removeWorldshape}).</li>
 *   <li>Java-side declarations (consumers calling {@code declareWorldshape} directly)
 *       are <b>not</b> touched — this listener only owns JSON-sourced state.</li>
 *   <li>If a JSON file fails to decode, that single entry is skipped with an error log;
 *       the rest still apply. Set system property {@code -Disekai.strict=true} to flip
 *       this — under strict mode, any decode failure throws and aborts the entire reload,
 *       preventing a partially-applied pack from going live.</li>
 * </ul>
 *
 * <p>The companion {@code layered_worldshape/} directory is handled the same way; each
 * file there is a list of {@link LayeredDescriptor} for one dimension. Each layer carries
 * its own {@link com.kuronami.isekaiapi.api.remap.TransitionRule} that controls the seam
 * to the layer above it.
 */
@ApiStatus.Internal
public final class IsekaiReloadListener extends SimplePreparableReloadListener<Map<Identifier, JsonElement>> {

    private static final Gson GSON = new Gson();

    /** Directory under {@code data/<ns>/} scanned for single-layer worldshape JSON. */
    public static final String WORLDSHAPE_DIR = "isekai/worldshape";

    /** Directory under {@code data/<ns>/} scanned for multi-layer worldshape JSON. */
    public static final String LAYERED_DIR = "isekai/layered_worldshape";

    /**
     * Strict validation mode toggle (single canonical source:
     * {@link com.kuronami.isekaiapi.impl.IsekaiHealth#STRICT_MODE}, read once from
     * {@code -Disekai.strict=true}). When enabled, any decode/declare failure during reload
     * throws and aborts the whole reload — Minecraft falls back to the previously-good pack
     * state, surfacing the underlying exception in the server log instead of letting a
     * half-applied pack go live.
     */
    public static final boolean STRICT_MODE = com.kuronami.isekaiapi.impl.IsekaiHealth.STRICT_MODE;

    /**
     * Scopes most recently loaded from JSON by this listener. Retained per {@link Scope} so a
     * reload that deletes or re-scopes one file removes only its stale scope without leaving
     * zombie stacks or disturbing sibling scopes for the same dimension.
     */
    private final Set<Scope> lastJsonScopes = new HashSet<>();

    /** Whether this listener loads single-layer or layered descriptors. */
    private final Mode mode;

    /** Directory under {@code data/<ns>/} scanned for JSON entries. */
    private final String directory;

    public enum Mode { SINGLE, LAYERED }

    private IsekaiReloadListener(Mode mode, String directory) {
        this.mode = mode;
        this.directory = directory;
    }

    /** Listener for {@code data/<ns>/isekai/worldshape/*.json}. */
    public static IsekaiReloadListener forSingleLayer() {
        return new IsekaiReloadListener(Mode.SINGLE, WORLDSHAPE_DIR);
    }

    /** Listener for {@code data/<ns>/isekai/layered_worldshape/*.json}. */
    public static IsekaiReloadListener forLayered() {
        return new IsekaiReloadListener(Mode.LAYERED, LAYERED_DIR);
    }

    @Override
    protected Map<Identifier, JsonElement> prepare(ResourceManager rm, ProfilerFiller profiler) {
        Map<Identifier, JsonElement> entries = new LinkedHashMap<>();
        for (var e : FileToIdConverter.json(directory).listMatchingResources(rm).entrySet()) {
            try (var reader = new java.io.InputStreamReader(e.getValue().open(),
                    java.nio.charset.StandardCharsets.UTF_8)) {
                JsonElement el = GsonHelper.fromJson(GSON, reader, JsonElement.class);
                if (el != null) {
                    entries.put(e.getKey(), el);
                }
            } catch (java.io.IOException | RuntimeException ex) {
                IsekaiApi.LOGGER.error("[Isekai] reload: failed to read {}: {}", e.getKey(), ex.getMessage());
            }
        }
        return entries;
    }

    @Override
    protected void apply(Map<Identifier, JsonElement> entries, ResourceManager rm, ProfilerFiller profiler) {
        IsekaiApi.LOGGER.info("[Isekai] reload: {} mode={}, {} entries (strict={})",
                mode == Mode.SINGLE ? WORLDSHAPE_DIR : LAYERED_DIR, mode, entries.size(), STRICT_MODE);

        Set<Scope> previous = Set.copyOf(lastJsonScopes);
        lastJsonScopes.clear();

        java.util.List<String> failedIds = new java.util.ArrayList<>();
        if (mode == Mode.SINGLE) {
            for (Map.Entry<Identifier, JsonElement> e : entries.entrySet()) {
                applySingle(e.getKey(), e.getValue(), failedIds);
            }
        } else {
            for (Map.Entry<Identifier, JsonElement> e : entries.entrySet()) {
                applyLayered(e.getKey(), e.getValue(), failedIds);
            }
        }

        String dir = mode == Mode.SINGLE ? WORLDSHAPE_DIR : LAYERED_DIR;
        if (STRICT_MODE && !failedIds.isEmpty()) {
            // Throwing here aborts the entire reload; Minecraft restores the previous pack
            // state and logs the failure. Lenient mode just continues with whatever succeeded.
            throw new IllegalStateException(
                    "Isekai strict mode: aborting reload — " + failedIds.size()
                            + " " + dir + " entries failed: " + failedIds);
        }

        // Lenient mode: surface the drops so they aren't silent. Per-entry errors were already
        // logged above; record the set (replacing this directory's prior list) for /isekai stats
        // and emit one aggregate WARN so a skimmed log still shows something went wrong.
        com.kuronami.isekaiapi.impl.IsekaiHealth.setDroppedForDirectory(dir, failedIds);
        if (!failedIds.isEmpty()) {
            IsekaiApi.LOGGER.warn("[Isekai] reload: {} {} entr(ies) skipped (lenient): {}",
                    failedIds.size(), dir, failedIds);
        }

        // Remove scopes that were in JSON before but not in the new pack.
        for (Scope stale : previous) {
            if (!lastJsonScopes.contains(stale)) {
                if (Isekai.remap() instanceof IsekaiRemapImpl impl) {
                    if (mode == Mode.SINGLE) {
                        impl.removeSingleLayerScope(stale);
                    } else {
                        impl.removeLayeredScope(stale);
                    }
                } else {
                    Isekai.remap().removeWorldshape(stale.dimension());
                }
                IsekaiApi.LOGGER.info("[Isekai] reload: removed stale JSON-sourced {} worldshape for {}",
                        mode, stale);
            }
        }
    }

    private void applySingle(Identifier entryId, JsonElement json, java.util.List<String> failedIds) {
        DataResult<WorldshapeDescriptor> result = decode(WorldshapeDescriptor.CODEC, json, entryId);
        boolean[] failed = {false};
        result.ifSuccess(d -> {
            try {
                Isekai.remap().declareWorldshape(d);
                lastJsonScopes.add(d.scope());
            } catch (RuntimeException ex) {
                IsekaiApi.LOGGER.error("[Isekai] reload: declareWorldshape failed for {}: {}",
                        entryId, ex.getMessage());
                failed[0] = true;
            }
        });
        result.ifError(err -> {
            IsekaiApi.LOGGER.error("[Isekai] reload: failed to decode {}: {}", entryId, err.message());
            failed[0] = true;
        });
        if (failed[0]) failedIds.add(entryId.toString());
    }

    /**
     * Layered JSON shape. The transition lives on each layer and governs the seam to the
     * layer above it; there is no file-level transition field (one would be strictly less
     * expressive, and {@link LayeredFile} does not read it).
     * <pre>
     * {
     *   "dimension": "minecraft:overworld",
     *   "layers": [ { "y_range": ..., "descriptor": ..., "transition": ... }, ... ]
     * }
     * </pre>
     */
    private void applyLayered(Identifier entryId, JsonElement json, java.util.List<String> failedIds) {
        DataResult<LayeredFile> result = decode(LayeredFile.CODEC, json, entryId);
        boolean[] failed = {false};
        result.ifSuccess(f -> {
            try {
                Isekai.remap().declareLayeredWorldshape(f.dimension(), f.layers());
                Scope head = f.layers().get(0).descriptor().scope();
                lastJsonScopes.add(new Scope(f.dimension(), head.requiredDimensionTypes()));
            } catch (RuntimeException ex) {
                IsekaiApi.LOGGER.error("[Isekai] reload: declareLayeredWorldshape failed for {}: {}",
                        entryId, ex.getMessage());
                failed[0] = true;
            }
        });
        result.ifError(err -> {
            IsekaiApi.LOGGER.error("[Isekai] reload: failed to decode {}: {}", entryId, err.message());
            failed[0] = true;
        });
        if (failed[0]) failedIds.add(entryId.toString());
    }

    private static <T> DataResult<T> decode(Codec<T> codec, JsonElement json, Identifier id) {
        try {
            return codec.parse(JsonOps.INSTANCE, json);
        } catch (IllegalArgumentException e) {
            // Codec invariant violation that wasn't wrapped in DataResult
            return DataResult.error(() -> "invariant violation in " + id + ": " + e.getMessage());
        }
    }

    /**
     * Wire format for one file under {@code isekai/layered_worldshape/}. Each layer's
     * {@link LayeredDescriptor#transition()} controls the seam to the layer above it —
     * there is no file-level transition, since per-layer is strictly more expressive.
     */
    public record LayeredFile(
            net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension,
            List<LayeredDescriptor> layers
    ) {
        public LayeredFile {
            layers = List.copyOf(layers);
            if (layers.isEmpty()) {
                throw new IllegalArgumentException("layered_worldshape: layers must not be empty");
            }
        }

        public static final Codec<LayeredFile> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
                net.minecraft.resources.ResourceKey.codec(net.minecraft.core.registries.Registries.DIMENSION)
                        .fieldOf("dimension").forGetter(LayeredFile::dimension),
                LayeredDescriptor.CODEC.listOf().fieldOf("layers").forGetter(LayeredFile::layers)
        ).apply(i, LayeredFile::new));
    }
}
