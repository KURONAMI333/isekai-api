package com.kuronami.isekaiapi.api.injection;

import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.Optional;

/**
 * The registry of coexistence-layer declarations — the third facade of
 * {@code Isekai}, next to query and remap. Obtain it via
 * {@link com.kuronami.isekaiapi.api.Isekai#injections()}.
 *
 * <p>Declarations enter through two doors that share one store: Java code
 * calling {@link #register(ResourceLocation, WorldgenInjection)}, and datapack
 * JSON under {@code data/<ns>/isekai/injection/*.json} loaded by the reload
 * pipeline. The datapack door owns its ids: on reload, JSON declarations that
 * disappeared are removed, while Java declarations are left alone.
 *
 * <p>Registering a declaration only records it. Nothing changes in the world
 * until the server-start applier runs — and when no active declaration names
 * a dimension, that dimension's generator is never touched at all.
 * @since 3.1.0
 */
public interface IsekaiInjections {

    /**
     * Record {@code injection} under {@code id}, replacing any declaration
     * already held under that id. Java registrations survive datapack reloads
     * and server stops — they stay registered for later worlds in the same JVM
     * until {@link #unregister} removes them, so register once at mod
     * construction/setup rather than per world.
     *
     * <p>Registration only records the declaration; the applier runs at server
     * start (NeoForge: at the tail of the biome-modifier pass, rescued by a
     * highest-priority {@code ServerAboutToStartEvent} handler; Fabric: at
     * {@code SERVER_STARTING}). Registering after levels exist has no effect
     * on the running world — the declaration applies from the next server
     * start. The reliable registration windows are therefore mod
     * construction/common setup and, on NeoForge, a
     * {@code ServerAboutToStartEvent} handler at {@code EventPriority.HIGHEST}.
     * @since 3.1.0
     */
    void register(ResourceLocation id, WorldgenInjection injection);

    /**
     * Remove the declaration held under {@code id}, whatever its source.
     * @return {@code true} when a declaration was removed
     * @since 3.1.0
     */
    boolean unregister(ResourceLocation id);

    /**
     * The declaration held under {@code id}, if any.
     * @since 3.1.0
     */
    Optional<WorldgenInjection> get(ResourceLocation id);

    /**
     * Every registered declaration by id, as an unmodifiable snapshot sorted
     * by id.
     * @since 3.1.0
     */
    Map<ResourceLocation, WorldgenInjection> all();

    /**
     * The declarations that name {@code dimension} in their dimension list,
     * as an unmodifiable snapshot sorted by id.
     * @since 3.1.0
     */
    Map<ResourceLocation, WorldgenInjection> forDimension(ResourceKey<Level> dimension);
}
