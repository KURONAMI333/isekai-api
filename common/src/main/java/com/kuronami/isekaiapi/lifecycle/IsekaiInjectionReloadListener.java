package com.kuronami.isekaiapi.lifecycle;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.injection.WorldgenInjection;
import com.kuronami.isekaiapi.impl.IsekaiHealth;
import com.kuronami.isekaiapi.impl.IsekaiInternal;
import com.kuronami.isekaiapi.impl.injection.IsekaiInjectionsImpl;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Loads {@code data/<ns>/isekai/injection/*.json} on every datapack reload,
 * one {@link WorldgenInjection} per file, mirroring
 * {@link IsekaiReloadListener}'s worldshape pipeline.
 *
 * <p>Reload model: on every reload, declarations this listener registered
 * from the previous pack are removed first, then the new pack's files are
 * registered. Java-side declarations are never touched. A file that fails to
 * decode is skipped with an error log (lenient mode) or aborts the reload
 * (strict mode, {@code -Disekai.strict=true}), exactly like worldshapes.
 *
 * <p>The declarations recorded here take effect at the next server start
 * (or, on Fabric, at the next worldshape pass against freshly rebuilt
 * registries); a mid-session {@code /reload} updates the registry but does
 * not retroactively wrap generators of already-loaded levels.
 */
@ApiStatus.Internal
public final class IsekaiInjectionReloadListener extends SimpleJsonResourceReloadListener {

    /** Directory under {@code data/<ns>/} scanned for injection JSON. */
    public static final String INJECTION_DIR = "isekai/injection";

    /** Ids most recently registered from JSON by this listener instance. */
    private final Set<ResourceLocation> lastJsonIds = new HashSet<>();

    private IsekaiInjectionReloadListener() {
        super(new Gson(), INJECTION_DIR);
    }

    /** Listener for {@code data/<ns>/isekai/injection/*.json}. */
    public static IsekaiInjectionReloadListener create() {
        return new IsekaiInjectionReloadListener();
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> entries, ResourceManager rm, ProfilerFiller profiler) {
        IsekaiApi.LOGGER.info("[Isekai] reload: {} {} entries (strict={})",
                INJECTION_DIR, entries.size(), IsekaiReloadListener.STRICT_MODE);

        IsekaiInjectionsImpl impl = IsekaiInternal.injectionsImpl();
        List<String> failedIds = new ArrayList<>();

        for (Map.Entry<ResourceLocation, JsonElement> entry : entries.entrySet()) {
            applyOne(impl, entry.getKey(), entry.getValue(), failedIds);
        }
        // Ids registered from the previous pack but absent now are stale.
        Set<ResourceLocation> previous = Set.copyOf(lastJsonIds);
        lastJsonIds.clear();
        lastJsonIds.addAll(
                entries.keySet().stream().filter(impl::isJsonId).toList());
        for (ResourceLocation stale : previous) {
            if (impl.unregisterFromJson(stale)) {
                IsekaiApi.LOGGER.info("[Isekai] reload: removed stale JSON-sourced injection {}",
                        stale);
            }
        }
        // Entries that failed this time were never registered; make sure a
        // same-id previous registration does not survive as a zombie either.
        for (String failed : failedIds) {
            lastJsonIds.remove(ResourceLocation.parse(failed));
            impl.unregisterFromJson(ResourceLocation.parse(failed));
        }

        if (IsekaiReloadListener.STRICT_MODE && !failedIds.isEmpty()) {
            throw new IllegalStateException(
                    "Isekai strict mode: aborting reload — " + failedIds.size()
                            + " " + INJECTION_DIR + " entries failed: " + failedIds);
        }
        IsekaiHealth.setDroppedForDirectory(INJECTION_DIR, failedIds);
        if (!failedIds.isEmpty()) {
            IsekaiApi.LOGGER.warn("[Isekai] reload: {} {} entr(ies) skipped (lenient): {}",
                    failedIds.size(), INJECTION_DIR, failedIds);
        }
    }

    private void applyOne(IsekaiInjectionsImpl impl, ResourceLocation entryId, JsonElement json,
                          List<String> failedIds) {
        DataResult<WorldgenInjection> result = decode(WorldgenInjection.CODEC, json, entryId);
        boolean[] failed = {false};
        result.ifSuccess(injection -> {
            try {
                impl.registerFromJson(entryId, injection);
            } catch (RuntimeException ex) {
                IsekaiApi.LOGGER.error("[Isekai] reload: register injection failed for {}: {}",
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

    private static <T> DataResult<T> decode(Codec<T> codec, JsonElement json, ResourceLocation id) {
        try {
            return codec.parse(JsonOps.INSTANCE, json);
        } catch (IllegalArgumentException e) {
            return DataResult.error(() -> "invariant violation in " + id + ": " + e.getMessage());
        }
    }
}
