package com.kuronami.isekaiapi.platform.neoforge;

import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.network.AtmosphereSyncServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.ApiStatus;

/**
 * NeoForge event wiring for {@link AtmosphereSyncServer}: the datapack sync, dimension change and
 * respawn triggers, plus the optional-channel check the packet listener owns.
 * @since 3.1.0
 */
@ApiStatus.Internal
@EventBusSubscriber(modid = IsekaiApi.MODID)
public final class NeoForgeAtmosphereEvents {

    private NeoForgeAtmosphereEvents() {}

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        event.getRelevantPlayers().forEach(AtmosphereSyncServer::sync);
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            AtmosphereSyncServer.sync(player);
        }
    }

    /** Respawning in another dimension (death, leaving the End) does not fire a dimension change. */
    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            AtmosphereSyncServer.sync(player);
        }
    }
}
