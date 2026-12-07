package com.kuronami.isekaiapi.platform.fabric;

import com.kuronami.isekaiapi.network.AtmosphereSyncPayload;
import com.kuronami.isekaiapi.platform.IsekaiPlatform;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Fabric implementation of {@link IsekaiPlatform}.
 *
 * <p>The current server is tracked from the lifecycle events (set on
 * {@code SERVER_STARTING}, cleared on {@code SERVER_STOPPING}) because Fabric has
 * no {@code ServerLifecycleHooks} equivalent. The pre-edit generation settings
 * are snapshotted per {@link Biome} instance before the worldshape pass runs —
 * Fabric biomes are mutable singletons, so without the snapshot the scanner
 * could no longer tell what was originally there once the pass writes back.
 * @since 3.1.0
 */
@ApiStatus.Internal
public final class FabricIsekaiPlatform implements IsekaiPlatform {

    private volatile MinecraftServer currentServer;

    private final Map<Biome, BiomeGenerationSettings> originals = new IdentityHashMap<>();

    /** Set/clear the current server from the lifecycle events. */
    public void setCurrentServer(@Nullable MinecraftServer server) {
        this.currentServer = server;
    }

    @Override
    public @Nullable MinecraftServer currentServer() {
        return currentServer;
    }

    @Override
    public boolean isModLoaded(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }

    @Override
    public boolean isClientDist() {
        return FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT;
    }

    @Override
    public void sendAtmosphereSync(ServerPlayer player, AtmosphereSyncPayload payload) {
        if (player.connection == null) return;
        if (!ServerPlayNetworking.canSend(player, AtmosphereSyncPayload.TYPE)) return;
        ServerPlayNetworking.send(player, payload);
    }

    @Override
    public BiomeGenerationSettings originalGenerationSettings(Biome biome) {
        BiomeGenerationSettings cached = originals.get(biome);
        if (cached != null) return cached;
        // The runner snapshots every biome before scanning, so reaching here means
        // a scan on a biome instance the snapshot has not seen (fresh datapack
        // reload). Its current settings still are the pre-edit ones at that point,
        // so registering them keeps the scanner honest instead of throwing.
        BiomeGenerationSettings current = biome.getGenerationSettings();
        originals.put(biome, current);
        return current;
    }

    /** Record the current (pre-edit) generation settings of every registered biome not yet seen. */
    public void snapshotOriginals(MinecraftServer server) {
        server.registryAccess().lookupOrThrow(Registries.BIOME).listElements()
                .forEach(ref -> originals.putIfAbsent(ref.value(), ref.value().getGenerationSettings()));
    }

    /** Drop the snapshot cache; called when the server stops. */
    public void clearOriginals() {
        originals.clear();
    }
}
