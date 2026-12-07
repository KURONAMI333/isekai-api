package com.kuronami.isekaiapi;

import com.kuronami.isekaiapi.network.AtmosphereSyncCache;
import com.kuronami.isekaiapi.network.AtmosphereSyncPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.jetbrains.annotations.ApiStatus;

/**
 * Fabric client entrypoint: receives the server-sent atmosphere bands into
 * {@link AtmosphereSyncCache}, on the client thread. The fog/sky application
 * lives in {@code FogRendererMixin} and the common sky-colour mixin, both
 * resolving through {@code ClientAtmosphereResolver}.
 * @since 3.1.0
 */
@ApiStatus.Internal
public final class FabricIsekaiClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(AtmosphereSyncPayload.CHANNEL,
                (client, handler, buf, sender) -> {
                    // Decode on the network thread before Fabric releases buf.
                    AtmosphereSyncPayload payload = AtmosphereSyncPayload.decode(buf);
                    client.execute(() -> AtmosphereSyncCache.accept(payload));
                });
        // Drop the previous server's bands on disconnect, mirroring the NeoForge
        // client's LoggingOut handler: without this, connecting to a server that
        // sends no atmosphere would keep resolving through the stale cache.
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> AtmosphereSyncCache.clear());
    }
}
