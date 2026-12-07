package com.kuronami.isekaiapi.network;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.simple.SimpleChannel;
import org.jetbrains.annotations.ApiStatus;

import java.util.Optional;

/**
 * Registers the {@link AtmosphereSyncPayload} channel.
 *
 * <p>The channel is <b>optional</b>: a vanilla client, or a Forge client without Isekai API,
 * still completes the handshake. The server side checks
 * {@link SimpleChannel#isRemotePresent} before sending, so an absent channel costs nothing.
 * Registration and the cache handler contain no client-only types, so this class is safe to
 * load on a dedicated server.
 * @since 3.0.0
 */
@ApiStatus.Internal
public final class AtmosphereSyncNetwork {

    /** Protocol version of the channel; bump when the payload shape changes. @since 3.0.0 */
    private static final String VERSION = "1";

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            AtmosphereSyncPayload.CHANNEL,
            () -> VERSION,
            NetworkRegistry.acceptMissingOr(VERSION),
            NetworkRegistry.acceptMissingOr(VERSION));

    private AtmosphereSyncNetwork() {}

    /** Registers the message type; called from {@code ForgeIsekaiApi}'s constructor. */
    public static void register() {
        CHANNEL.registerMessage(0, AtmosphereSyncPayload.class,
                (payload, buf) -> AtmosphereSyncPayload.encode(buf, payload),
                AtmosphereSyncPayload::decode,
                (payload, context) -> {
                    context.get().enqueueWork(() -> AtmosphereSyncCache.accept(payload));
                    context.get().setPacketHandled(true);
                },
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    /** {@code true} when the player's client negotiated the (optional) channel. */
    public static boolean isRemotePresent(ServerPlayer player) {
        return player.connection != null
                && CHANNEL.isRemotePresent(player.connection.connection);
    }

    /** Send one payload, silently skipping vanilla clients with no channel. */
    public static void send(ServerPlayer player, AtmosphereSyncPayload payload) {
        if (player.connection == null) return;
        if (!isRemotePresent(player)) return;
        CHANNEL.sendTo(payload, player.connection.connection, NetworkDirection.PLAY_TO_CLIENT);
    }
}
