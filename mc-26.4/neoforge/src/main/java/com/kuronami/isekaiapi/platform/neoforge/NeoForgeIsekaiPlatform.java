package com.kuronami.isekaiapi.platform.neoforge;

import com.kuronami.isekaiapi.mixin.ChunkGeneratorBiomeSourceAccessor;
import com.kuronami.isekaiapi.network.AtmosphereSyncPayload;
import com.kuronami.isekaiapi.platform.IsekaiPlatform;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.util.Lazy;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * NeoForge implementation of {@link IsekaiPlatform}. Every method is a direct delegation to
 * the API the shared code used before the SPI existed, so this file is the only place a
 * NeoForge class name is needed for these four concerns.
 * @since 3.1.0
 */
@ApiStatus.Internal
public final class NeoForgeIsekaiPlatform implements IsekaiPlatform {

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
        return FMLEnvironment.getDist().isClient();
    }

    @Override
    public BiomeGenerationSettings originalGenerationSettings(Biome biome) {
        return biome.modifiableBiomeInfo().getOriginalBiomeInfo().generationSettings();
    }

    @Override
    public void refreshFeaturesPerStep(ChunkGenerator generator) {
        // NeoForge's ChunkGenerator keeps featuresPerStep as a Lazy and casts
        // to it in refreshFeaturesPerStep(). Installing a Guava memoized
        // supplier would make any later refresh (ours or another mod's) fail
        // with a ClassCastException, so the replacement must stay a Lazy.
        // A fresh Lazy is installed (reading the generator's current biome
        // source at evaluation time — the vanilla supplier captured the
        // constructor-time source, which a wrapped generator no longer uses)
        // and then invalidated through the loader helper.
        var access = (ChunkGeneratorBiomeSourceAccessor) (Object) generator;
        access.isekai$setFeaturesPerStep(Lazy.of(() ->
                FeatureSorter.buildFeaturesPerStep(
                        List.copyOf(generator.getBiomeSource().possibleBiomes()),
                        holder -> holder.value().getGenerationSettings().features(), true)));
        generator.refreshFeaturesPerStep();
    }

    @Override
    public void sendAtmosphereSync(ServerPlayer player, AtmosphereSyncPayload payload) {
        if (player.connection == null) return;
        if (!player.connection.hasChannel(AtmosphereSyncPayload.TYPE)) return;
        PacketDistributor.sendToPlayer(player, payload);
    }
}
