package com.kuronami.isekaiapi.lifecycle;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.impl.IsekaiHealth;
import com.kuronami.isekaiapi.impl.IsekaiInternal;
import com.kuronami.isekaiapi.impl.injection.IsekaiInjectionsImpl;
import com.kuronami.isekaiapi.platform.IsekaiPlatforms;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Loads {@code data/<ns>/isekai/injection/*.json} on every datapack reload,
 * one {@link com.kuronami.isekaiapi.api.injection.WorldgenInjection} per file,
 * mirroring {@link IsekaiReloadListener}'s worldshape pipeline.
 *
 * <p>Reload model: files are first kept as raw JSON in the injection store,
 * then decoded. A document whose density functions reference registry
 * entries by name (for example
 * {@code {"type":"minecraft:noise","noise":"minecraft:ridge",...}}) can only
 * decode against a {@code RegistryOps}, which needs a live registry access —
 * at initial load there is none yet, so undecodable-here documents stay
 * pending and the applier decodes them at server start against the final
 * registries. During a {@code /reload} on a running server this listener
 * attempts the decode immediately (against that server's registries) and
 * keeps failures pending for the next start. Java-side declarations are
 * never touched by reloads; datapack declarations whose files vanish are
 * removed.
 *
 * <p>Declarations take effect at the next server start. A mid-session
 * {@code /reload} that changes the declaration set logs a warning that a
 * restart is required — already-loaded levels keep the generators they were
 * created with.
 */
@ApiStatus.Internal
public final class IsekaiInjectionReloadListener extends SimplePreparableReloadListener<Map<Identifier, JsonElement>> {

    private static final Gson GSON = new Gson();

    /** Directory under {@code data/<ns>/} scanned for injection JSON. */
    public static final String INJECTION_DIR = "isekai/injection";

    /** Raw documents seen at the previous apply, for restart-warning diffs. */
    private final Map<Identifier, String> lastRawById = new LinkedHashMap<>();

    private IsekaiInjectionReloadListener() {
    }

    @Override
    protected Map<Identifier, JsonElement> prepare(ResourceManager rm, ProfilerFiller profiler) {
        Map<Identifier, JsonElement> entries = new LinkedHashMap<>();
        for (var e : FileToIdConverter.json(INJECTION_DIR).listMatchingResources(rm).entrySet()) {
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

    /** Listener for {@code data/<ns>/isekai/injection/*.json}. */
    public static IsekaiInjectionReloadListener create() {
        return new IsekaiInjectionReloadListener();
    }

    @Override
    protected void apply(Map<Identifier, JsonElement> entries, ResourceManager rm, ProfilerFiller profiler) {
        IsekaiApi.LOGGER.info("[Isekai] reload: {} {} entries (strict={})",
                INJECTION_DIR, entries.size(), IsekaiReloadListener.STRICT_MODE);

        IsekaiInjectionsImpl impl = IsekaiInternal.injectionsImpl();

        // Drop datapack-owned declarations whose files vanished from the pack.
        Set<Identifier> previousJsonIds = impl.jsonSourcedIds();
        for (Identifier stale : previousJsonIds) {
            if (!entries.containsKey(stale) && impl.unregisterFromJson(stale)) {
                IsekaiApi.LOGGER.info("[Isekai] reload: removed stale JSON-sourced injection {}",
                        stale);
            }
        }

        // Keep every document raw first: registry-name references cannot
        // decode until a RegistryAccess exists.
        Map<Identifier, String> rawById = new LinkedHashMap<>();
        for (Map.Entry<Identifier, JsonElement> entry : entries.entrySet()) {
            impl.putPendingJson(entry.getKey(), entry.getValue());
            rawById.put(entry.getKey(), String.valueOf(entry.getValue()));
        }

        // With a running server we can attempt the registry-backed decode
        // right away (keeps /reload visible to validate); failures stay
        // pending for the applier's decode at the next start.
        List<String> failedIds = new ArrayList<>();
        MinecraftServer server = IsekaiPlatforms.get().currentServer();
        if (server != null) {
            failedIds.addAll(impl.decodePending(server.registryAccess(), true));
        }

        boolean declarationsChanged = !rawById.equals(lastRawById);
        lastRawById.clear();
        lastRawById.putAll(rawById);
        if (declarationsChanged && server != null && server.getAllLevels().iterator().hasNext()) {
            IsekaiApi.LOGGER.warn("[Isekai] coexistence injection declarations changed on reload — "
                    + "already-loaded levels keep their current generators; restart the server "
                    + "(or reload the world) for the new declarations to take effect");
            IsekaiHealth.markDegraded("coexistence declarations changed on reload; restart required");
        }

        if (IsekaiReloadListener.STRICT_MODE && !failedIds.isEmpty()) {
            throw new IllegalStateException(
                    "Isekai strict mode: aborting reload — " + failedIds.size()
                            + " " + INJECTION_DIR + " entries failed: " + failedIds);
        }
        IsekaiHealth.setDroppedForDirectory(INJECTION_DIR, failedIds);
        if (!failedIds.isEmpty()) {
            IsekaiApi.LOGGER.warn("[Isekai] reload: {} {} entr(ies) not yet decodable (kept pending "
                    + "for the next server start): {}",
                    failedIds.size(), INJECTION_DIR, failedIds);
        }
    }
}
