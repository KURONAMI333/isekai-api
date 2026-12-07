package com.kuronami.isekaiapi.platform.forge;

import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.network.AtmosphereSyncServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.ApiStatus;

/**
 * Forge event wiring for {@link AtmosphereSyncServer}: the datapack sync, dimension change and
 * respawn triggers, plus the optional-channel check the packet listener owns.
 * @since 3.1.0
 */
@ApiStatus.Internal
@Mod.EventBusSubscriber(modid = IsekaiApi.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ForgeAtmosphereEvents {

    private ForgeAtmosphereEvents() {}

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        event.getPlayerList().getPlayers().forEach(AtmosphereSyncServer::sync);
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
