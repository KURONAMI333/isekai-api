package com.kuronami.isekaiapi.client;

import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.remap.ClientAtmosphereOverride;
import com.kuronami.isekaiapi.network.AtmosphereSyncCache;
import com.kuronami.isekaiapi.network.ClientAtmosphereResolver;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.jetbrains.annotations.ApiStatus;

/**
 * Client-side atmosphere bookkeeping for NeoForge.
 *
 * <p>Sky/fog application itself lives in the loader-neutral
 * {@code SkyColorLayerMixin} / {@code ClientLevelSkyColorMixin} (26.x
 * environment-attribute layers), which resolve
 * through {@link ClientAtmosphereResolver}; this class only drops the server-sent bands
 * on logout so the next world starts from its own state. Runs only on the client (the
 * {@link Dist#CLIENT}-annotated subscriber means this class is never loaded on a
 * dedicated server).
 */
@ApiStatus.Internal
@EventBusSubscriber(modid = IsekaiApi.MODID, value = Dist.CLIENT)
public final class IsekaiClientAtmosphere {

    private IsekaiClientAtmosphere() {}

    /** Drop the server-sent copy so the next world starts from its own registry. */
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        AtmosphereSyncCache.clear();
    }

    /**
     * Sky colour override active at {@code y} in {@code dimension}, or {@code null} when none
     * applies. Kept so the resolution order stays identical to the fog hooks.
     */
    public static Integer activeSkyColor(ResourceKey<Level> dimension, double y) {
        return ClientAtmosphereResolver.activeSkyColor(dimension, y);
    }

    /**
     * Resolve the {@link ClientAtmosphereOverride} active at the camera's Y. Returns
     * {@code null} when there's no dimension, no descriptor at that Y, or the descriptor has
     * no client-atmosphere overrides set.
     */
    private static ClientAtmosphereOverride activeFor(ResourceKey<Level> dimension, double cameraY) {
        return ClientAtmosphereResolver.activeFor(dimension, cameraY);
    }
}
