package com.kuronami.isekaiapi.impl.injection;

import com.kuronami.isekaiapi.api.injection.IsekaiInjections;
import com.kuronami.isekaiapi.api.injection.WorldgenInjection;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.ApiStatus;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * In-memory store behind {@link IsekaiInjections}. One map holds both doors'
 * declarations; a side set remembers which ids arrived from datapack JSON so
 * a reload can drop exactly those (and only those) when their files vanish.
 *
 * <p>All methods synchronize on the store itself: registrations happen on the
 * server thread (reload pipeline, mod construction) while the applier reads
 * on the same thread, but a consumer registering from another thread must not
 * corrupt the map either. Snapshots handed out are unmodifiable copies sorted
 * by id, so iteration order never depends on registration timing.
 */
@ApiStatus.Internal
public final class IsekaiInjectionsImpl implements IsekaiInjections {

    private final Map<ResourceLocation, WorldgenInjection> declarations = new LinkedHashMap<>();
    private final Set<ResourceLocation> jsonIds = new LinkedHashSet<>();

    @Override
    public synchronized void register(ResourceLocation id, WorldgenInjection injection) {
        declarations.put(Objects.requireNonNull(id, "id"),
                Objects.requireNonNull(injection, "injection"));
        // A Java registration under a JSON id takes ownership of that id: the
        // next reload must not remove it as a stale JSON declaration.
        jsonIds.remove(id);
    }

    /** Record a datapack-sourced declaration (reload pipeline door). */
    public synchronized void registerFromJson(ResourceLocation id, WorldgenInjection injection) {
        declarations.put(Objects.requireNonNull(id, "id"),
                Objects.requireNonNull(injection, "injection"));
        jsonIds.add(id);
    }

    @Override
    public synchronized boolean unregister(ResourceLocation id) {
        jsonIds.remove(id);
        return declarations.remove(id) != null;
    }

    /** Remove {@code id} only when it is currently owned by datapack JSON. */
    public synchronized boolean unregisterFromJson(ResourceLocation id) {
        if (!jsonIds.remove(id)) return false;
        return declarations.remove(id) != null;
    }

    /** Whether {@code id} is currently owned by datapack JSON. */
    public synchronized boolean isJsonId(ResourceLocation id) {
        return jsonIds.contains(id);
    }

    @Override
    public synchronized Optional<WorldgenInjection> get(ResourceLocation id) {
        return Optional.ofNullable(declarations.get(id));
    }

    @Override
    public synchronized Map<ResourceLocation, WorldgenInjection> all() {
        return sortedCopy(declarations);
    }

    @Override
    public synchronized Map<ResourceLocation, WorldgenInjection> forDimension(ResourceKey<Level> dimension) {
        Map<ResourceLocation, WorldgenInjection> filtered = new LinkedHashMap<>();
        declarations.forEach((id, injection) -> {
            if (injection.dimensions().contains(dimension)) {
                filtered.put(id, injection);
            }
        });
        return sortedCopy(filtered);
    }

    /** Drop every declaration, both doors. Called when the server stops. */
    public synchronized void clearAll() {
        declarations.clear();
        jsonIds.clear();
    }

    private static Map<ResourceLocation, WorldgenInjection> sortedCopy(
            Map<ResourceLocation, WorldgenInjection> source) {
        Map<ResourceLocation, WorldgenInjection> copy = new TreeMap<>();
        copy.putAll(source);
        return java.util.Collections.unmodifiableMap(copy);
    }
}
