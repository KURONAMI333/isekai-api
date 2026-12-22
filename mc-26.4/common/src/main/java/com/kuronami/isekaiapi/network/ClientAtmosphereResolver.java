package com.kuronami.isekaiapi.network;

import com.kuronami.isekaiapi.api.Isekai;
import com.kuronami.isekaiapi.api.remap.ClientAtmosphereOverride;
import com.kuronami.isekaiapi.api.remap.WorldshapeDescriptor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * Resolves the {@link ClientAtmosphereOverride} active at a camera Y in a dimension:
 * the server-sent copy from {@link AtmosphereSyncCache} when the server has answered
 * for that dimension, otherwise the local descriptor registry. Loader client hooks
 * (fog events) and the sky-colour mixin all resolve through here so the order stays
 * identical everywhere.
 */
@ApiStatus.Internal
public final class ClientAtmosphereResolver {

    private ClientAtmosphereResolver() {}

    /**
     * Sky colour override active at {@code y} in {@code dimension}, or {@code null}
     * when none applies.
     */
    public static @Nullable Integer activeSkyColor(ResourceKey<Level> dimension, double y) {
        ClientAtmosphereOverride client = activeFor(dimension, y);
        return client == null ? null : client.skyColor().orElse(null);
    }

    /**
     * Resolve the {@link ClientAtmosphereOverride} active at the camera's Y. Returns
     * {@code null} when there's no dimension, no descriptor at that Y, or the descriptor has
     * no client-atmosphere overrides set — letting the caller short-circuit.
     *
     * <p>Once the server has sent a payload for {@code dimension}, the band it carries is
     * authoritative (an empty band list means "none"). Falling back to the local registry only
     * while the payload is still unknown keeps single-player unchanged and prevents a stale
     * local declaration from shadowing the server's answer.
     */
    public static @Nullable ClientAtmosphereOverride activeFor(
            ResourceKey<Level> dimension, double cameraY) {
        if (dimension == null) return null;
        int y = (int) Math.floor(cameraY);
        if (AtmosphereSyncCache.knows(dimension)) {
            return AtmosphereSyncCache.at(dimension, y).orElse(null);
        }
        WorldshapeDescriptor desc = Isekai.remap().getDescriptorAt(dimension, y).orElse(null);
        if (desc == null) return null;
        ClientAtmosphereOverride client = desc.clientAtmosphere();
        return client.isNoOp() ? null : client;
    }
}
