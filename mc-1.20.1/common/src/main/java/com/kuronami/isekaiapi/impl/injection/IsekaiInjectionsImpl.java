package com.kuronami.isekaiapi.impl.injection;

import com.google.gson.JsonElement;
import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.injection.IsekaiInjections;
import com.kuronami.isekaiapi.api.injection.WorldgenInjection;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * In-memory store behind {@link IsekaiInjections}. Java registrations and
 * datapack-sourced declarations live in separate maps behind one merged view:
 * a Java registration under an id wins over a datapack declaration with the
 * same id, and clearing the datapack side (server stop) leaves Java
 * registrations untouched, so they survive into the next world of the same
 * JVM until explicitly unregistered.
 *
 * <p>Datapack JSON that may carry registry references (density-function names
 * inside a {@code wrap_noise_router} function) cannot always be decoded at
 * reload time, when no complete registry access exists yet. Such documents
 * are kept raw in {@link #pendingJson} and decoded with a real
 * {@link RegistryOps} once a server (and its registries) is available —
 * immediately on reload when a server is running, otherwise at the latest in
 * the applier pass at server start.
 *
 * <p>All methods synchronize on the store itself: registrations happen on the
 * server thread (reload pipeline, mod construction) while the applier reads
 * on the same thread, but a consumer registering from another thread must not
 * corrupt the maps either. Snapshots handed out are unmodifiable copies sorted
 * by id, so iteration order never depends on registration timing.
 */
@ApiStatus.Internal
public final class IsekaiInjectionsImpl implements IsekaiInjections {

    private final Map<ResourceLocation, WorldgenInjection> javaDeclarations = new LinkedHashMap<>();
    private final Map<ResourceLocation, WorldgenInjection> datapackDeclarations = new LinkedHashMap<>();
    private final Map<ResourceLocation, JsonElement> pendingJson = new LinkedHashMap<>();

    @Override
    public synchronized void register(ResourceLocation id, WorldgenInjection injection) {
        Objects.requireNonNull(id, "id");
        javaDeclarations.put(id, Objects.requireNonNull(injection, "injection"));
        // A Java registration under a JSON id takes ownership of that id: the
        // next reload must not remove it as a stale datapack declaration.
        datapackDeclarations.remove(id);
        pendingJson.remove(id);
    }

    /** Record a datapack-sourced declaration (reload pipeline door). */
    public synchronized void registerFromJson(ResourceLocation id, WorldgenInjection injection) {
        datapackDeclarations.put(Objects.requireNonNull(id, "id"),
                Objects.requireNonNull(injection, "injection"));
        pendingJson.remove(id);
    }

    @Override
    public synchronized boolean unregister(ResourceLocation id) {
        boolean removed = javaDeclarations.remove(id) != null;
        removed |= datapackDeclarations.remove(id) != null;
        removed |= pendingJson.remove(id) != null;
        return removed;
    }

    /** Remove {@code id} only when it is currently datapack-owned. */
    public synchronized boolean unregisterFromJson(ResourceLocation id) {
        boolean removed = datapackDeclarations.remove(id) != null;
        removed |= pendingJson.remove(id) != null;
        return removed;
    }

    /** Whether {@code id} is currently owned by datapack JSON (decoded or pending). */
    public synchronized boolean isJsonId(ResourceLocation id) {
        return datapackDeclarations.containsKey(id) || pendingJson.containsKey(id);
    }

    /** Every id currently owned by the datapack door (decoded and pending). */
    public synchronized Set<ResourceLocation> jsonSourcedIds() {
        Set<ResourceLocation> ids = new LinkedHashSet<>(datapackDeclarations.keySet());
        ids.addAll(pendingJson.keySet());
        return ids;
    }

    @Override
    public synchronized Optional<WorldgenInjection> get(ResourceLocation id) {
        WorldgenInjection java = javaDeclarations.get(id);
        return java != null ? Optional.of(java) : Optional.ofNullable(datapackDeclarations.get(id));
    }

    @Override
    public synchronized Map<ResourceLocation, WorldgenInjection> all() {
        Map<ResourceLocation, WorldgenInjection> merged = new LinkedHashMap<>(datapackDeclarations);
        merged.putAll(javaDeclarations);
        return sortedCopy(merged);
    }

    @Override
    public synchronized Map<ResourceLocation, WorldgenInjection> forDimension(ResourceKey<Level> dimension) {
        Map<ResourceLocation, WorldgenInjection> filtered = new LinkedHashMap<>();
        all().forEach((id, injection) -> {
            if (injection.dimensions().contains(dimension)) {
                filtered.put(id, injection);
            }
        });
        return sortedCopy(filtered);
    }

    /** Drop every declaration, both doors. Tests and explicit resets only. */
    public synchronized void clearAll() {
        javaDeclarations.clear();
        datapackDeclarations.clear();
        pendingJson.clear();
    }

    /**
     * Drop only the datapack door (decoded declarations and pending raw JSON).
     * Called when the server stops: Java registrations stay registered for the
     * next world in this JVM (only {@link #unregister} removes them), while
     * datapack declarations are re-read from the next start's datapack load.
     */
    public synchronized void clearDatapackDeclarations() {
        datapackDeclarations.clear();
        pendingJson.clear();
    }

    /** Keep a raw datapack document for later decoding against real registries. */
    public synchronized void putPendingJson(ResourceLocation id, JsonElement json) {
        pendingJson.put(Objects.requireNonNull(id, "id"), Objects.requireNonNull(json, "json"));
    }

    /** Forget one raw pending document without touching decoded declarations. */
    public synchronized void removePendingJson(ResourceLocation id) {
        pendingJson.remove(id);
    }

    /** Snapshot of the raw documents waiting for a registry-backed decode. */
    public synchronized Map<ResourceLocation, JsonElement> pendingJson() {
        return Map.copyOf(pendingJson);
    }

    /**
     * Decode every pending document against {@code access} and register the
     * results as datapack declarations. Successfully decoded documents leave
     * the pending map; failures are logged and reported (and also leave the
     * map unless {@code keepFailed} is set — the reload listener keeps them
     * for a later attempt with fresher registries, the applier does not).
     *
     * @return the ids that failed to decode, in encounter order
     */
    public synchronized List<String> decodePending(RegistryAccess access, boolean keepFailed) {
        if (pendingJson.isEmpty()) return List.of();
        var ops = RegistryOps.create(JsonOps.INSTANCE, access);
        List<String> failed = new ArrayList<>();
        for (Map.Entry<ResourceLocation, JsonElement> entry : List.copyOf(pendingJson.entrySet())) {
            ResourceLocation id = entry.getKey();
            var result = WorldgenInjection.CODEC.parse(ops, entry.getValue());
            boolean[] ok = {false};
            result.result().ifPresent(injection -> {
                datapackDeclarations.put(id, injection);
                ok[0] = true;
            });
            result.error().ifPresent(err -> IsekaiApi.LOGGER.error(
                    "[Isekai] reload: failed to decode {} against the live registries: {}",
                    id, err.message()));
            if (ok[0] || !keepFailed) {
                pendingJson.remove(id);
            }
            if (!ok[0]) failed.add(id.toString());
        }
        return failed;
    }

    private static Map<ResourceLocation, WorldgenInjection> sortedCopy(
            Map<ResourceLocation, WorldgenInjection> source) {
        Map<ResourceLocation, WorldgenInjection> copy = new TreeMap<>();
        copy.putAll(source);
        return java.util.Collections.unmodifiableMap(copy);
    }
}
