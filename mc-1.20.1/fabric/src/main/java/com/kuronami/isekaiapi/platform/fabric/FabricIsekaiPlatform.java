package com.kuronami.isekaiapi.platform.fabric;

import com.google.common.base.Suppliers;
import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.mixin.ChunkGeneratorBiomeSourceAccessor;
import com.kuronami.isekaiapi.network.AtmosphereSyncPayload;
import com.kuronami.isekaiapi.platform.IsekaiPlatform;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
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

    // Synchronized: the snapshot pass writes on the server thread while a lazy scan on a
    // chunk-generation thread can read the same map through originalGenerationSettings.
    private final Map<Biome, BiomeGenerationSettings> originals =
            Collections.synchronizedMap(new IdentityHashMap<>());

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
    public void refreshFeaturesPerStep(ChunkGenerator generator) {
        // Fabric's ChunkGenerator stores the supplier as a plain memoized
        // Supplier (no refresh helper, no Lazy cast), so reinstalling a
        // memoized supplier that reads the current biome source is the whole
        // refresh. The vanilla supplier captured the constructor-time source;
        // reading getBiomeSource() here keeps wrapped/extended sources in
        // the sorting set.
        var access = (ChunkGeneratorBiomeSourceAccessor) (Object) generator;
        access.isekai$setFeaturesPerStep(Suppliers.memoize(() ->
                FeatureSorter.buildFeaturesPerStep(
                        List.copyOf(generator.getBiomeSource().possibleBiomes()),
                        holder -> holder.value().getGenerationSettings().features(), true)));
    }

    @Override
    public void sendAtmosphereSync(ServerPlayer player, AtmosphereSyncPayload payload) {
        if (player.connection == null) return;
        if (!ServerPlayNetworking.canSend(player, AtmosphereSyncPayload.CHANNEL)) return;
        var buf = PacketByteBufs.create();
        AtmosphereSyncPayload.encode(buf, payload);
        ServerPlayNetworking.send(player, AtmosphereSyncPayload.CHANNEL, buf);
    }

    @Override
    public BiomeGenerationSettings originalGenerationSettings(Biome biome) {
        BiomeGenerationSettings cached = originals.get(biome);
        if (cached != null) return cached;
        // The runner snapshots every biome before scanning, so reaching here means
        // a scan on a biome instance the snapshot has not seen (fresh datapack
        // reload). Its current settings still are the pre-edit ones at that point,
        // so registering them keeps the scanner honest instead of throwing. If the
        // settings were already edited, registering them would publish the edited
        // ranges as the vanilla originals, which is wrong but recoverable — log it
        // so the sequence is diagnosable instead of silent.
        BiomeGenerationSettings current = biome.getGenerationSettings();
        originals.put(biome, current);
        IsekaiApi.LOGGER.warn(
                "[Isekai] registering un-snapshotted biome generation settings as the "
                        + "pre-edit originals (the startup snapshot pass missed this instance); "
                        + "its current settings are taken as the vanilla base");
        return current;
    }

    /** Record the current (pre-edit) generation settings of every registered biome not yet seen. */
    public void snapshotOriginals(MinecraftServer server) {
        server.registryAccess().lookup(Registries.BIOME).orElseThrow().listElements()
                .forEach(ref -> originals.putIfAbsent(ref.value(), ref.value().getGenerationSettings()));
    }

    /** Drop the snapshot cache; called when the server stops. */
    public void clearOriginals() {
        originals.clear();
    }
}
