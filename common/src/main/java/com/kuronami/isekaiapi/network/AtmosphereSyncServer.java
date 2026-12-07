package com.kuronami.isekaiapi.network;

import com.kuronami.isekaiapi.api.Isekai;
import com.kuronami.isekaiapi.platform.IsekaiPlatforms;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.ApiStatus;

/**
 * Pushes the active {@code client_atmosphere} to each connected client.
 *
 * <p>The three triggers live in the loader's event adapter
 * ({@code platform.neoforge.NeoForgeAtmosphereEvents}): a datapack sync (login and every
 * {@code /reload}, exactly when the server-side worldshape registry changes), a dimension change
 * (the payload is scoped to one dimension, so a player crossing into another one gets the new
 * bands), and a respawn (respawning in another dimension does not fire a dimension-change event).
 * This class keeps only the loader-neutral send, so the same three triggers can be wired to
 * another loader's events without touching the payload.
 *
 * <p>A client that never registered the optional channel (vanilla, or a loader without Isekai
 * API) is skipped by the platform; it keeps vanilla colours and its connection is unaffected.
 * @since 3.0.0
 */
@ApiStatus.Internal
public final class AtmosphereSyncServer {

    private AtmosphereSyncServer() {}

    /** Sends the current atmosphere to one player, skipping clients without the channel. */
    public static void sync(ServerPlayer player) {
        if (player.connection == null) return;
        IsekaiPlatforms.get().sendAtmosphereSync(player,
                AtmosphereSyncPayload.of(player.serverLevel().dimension(), Isekai.remap()));
    }
}
