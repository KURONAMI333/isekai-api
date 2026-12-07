package com.kuronami.isekaiapi.platform.forge;

import com.kuronami.isekaiapi.network.AtmosphereSyncNetwork;
import com.kuronami.isekaiapi.network.AtmosphereSyncPayload;
import com.kuronami.isekaiapi.platform.IsekaiPlatform;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * Forge implementation of {@link IsekaiPlatform}. Every method is a direct delegation to
 * the API the shared code used before the SPI existed, so this file is the only place a
 * Forge class name is needed for these concerns.
 *
 * <p>{@code refreshFeaturesPerStep} keeps the SPI default: Forge's
 * {@code ChunkGenerator} stores the supplier as a plain memoized
 * {@code Supplier} (no NeoForge {@code Lazy} cast), so the default
 * Guava-memoized replacement is safe here.
 * @since 3.1.0
 */
@ApiStatus.Internal
public final class ForgeIsekaiPlatform implements IsekaiPlatform {

    @Override
    public @Nullable MinecraftServer currentServer() {
        return ServerLifecycleHooks.getCurrentServer();
    }

    @Override
    public boolean isModLoaded(String modId) {
        return ModList.get().isLoaded(modId);
    }

    @Override
    public boolean isClientDist() {
        return FMLEnvironment.dist.isClient();
    }

    @Override
    public BiomeGenerationSettings originalGenerationSettings(Biome biome) {
        return biome.modifiableBiomeInfo().getOriginalBiomeInfo().generationSettings();
    }

    @Override
    public void sendAtmosphereSync(ServerPlayer player, AtmosphereSyncPayload payload) {
        AtmosphereSyncNetwork.send(player, payload);
    }
}
