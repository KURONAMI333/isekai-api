package com.kuronami.isekaiapi.api;

import com.kuronami.isekaiapi.api.injection.IsekaiInjections;
import com.kuronami.isekaiapi.api.query.IsekaiQuery;
import com.kuronami.isekaiapi.api.remap.IsekaiRemap;
import com.kuronami.isekaiapi.impl.IsekaiInternal;

/**
 * Public facade for consumers. Three access points:
 * <ul>
 *   <li>{@link #query()} — read vanilla + modded worldgen rules</li>
 *   <li>{@link #remap()} — declare your worldshape transformation</li>
 *   <li>{@link #injections()} — declare coexistence-layer edits to existing dimensions</li>
 * </ul>
 *
 * <p>Both pre-existing facades are backed by snapshot/registry state populated at
 * {@code ServerAboutToStartEvent} and refreshed on every datapack reload — queries
 * return real data once the server has started, and declarations take effect via the
 * accompanying NeoForge biome / structure modifiers
 * ({@code isekai_api:apply_worldshape} / {@code isekai_api:apply_worldshape_structures}).
 * Injections are applied once at server start, before any level exists.
 *
 * <p>Internal-use snapshot bridging (used by lifecycle hooks, biome modifier phase
 * appliers, and the structure-placement Mixin) lives in
 * {@code com.kuronami.isekaiapi.impl.IsekaiInternal}, not here. The public surface stays
 * minimal: query + remap + injections.
 * @since 1.0.0
 */
public final class Isekai {

    private Isekai() {}

    /** Read-only access to vanilla + modded worldgen rules. @since 1.0.0 */
    public static IsekaiQuery query() {
        return IsekaiInternal.query();
    }

    /** Declare and inspect worldshape transformations. @since 1.0.0 */
    public static IsekaiRemap remap() {
        return IsekaiInternal.remap();
    }

    /** Declare and inspect coexistence-layer injections into existing dimensions. @since 3.2.0 */
    public static IsekaiInjections injections() {
        return IsekaiInternal.injections();
    }
}
