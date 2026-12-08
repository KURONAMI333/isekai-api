package com.kuronami.isekaiapi.platform;

import com.google.common.base.Suppliers;
import com.kuronami.isekaiapi.mixin.ChunkGeneratorBiomeSourceAccessor;
import com.kuronami.isekaiapi.network.AtmosphereSyncPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.chunk.ChunkGenerator;

import java.util.List;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * The loader-facing surface the shared code is allowed to touch.
 *
 * <p>The worldgen logic moved off the loader names this interface: {@code impl},
 * {@code biomemodifier} and {@code biomemodifier.phase} (plus {@code survey} and the send
 * path in {@code network}) ask {@link IsekaiPlatforms#get()} for the running server, the
 * loaded-mod check, the physical side and the packet channel instead of naming a loader API.
 * A few classes stay loader-bound by nature and live beside their loader: the
 * {@code @EventBusSubscriber} wiring in {@code lifecycle} / {@code network}, the
 * {@code BiomeModifier} entry points in {@code biomemodifier}, {@code impl/wood} datagen, and
 * the mixins whose target is a loader class. Those are the adapters, not the shared logic.
 *
 * <p>Implementations are installed once at mod construction
 * ({@code IsekaiApi}'s constructor for NeoForge) and replaced in tests. There is no
 * {@link java.util.ServiceLoader} lookup: the platform is a process-wide singleton that the
 * loader entry point already knows how to create, and an explicit install makes the wiring
 * visible in one line instead of split across a {@code META-INF/services} file per loader.
 *
 * <p>Do not widen this interface for convenience. Every method here is a place where the
 * common code stops being common; a helper that can be written in terms of Mojang types
 * belongs in the shared class, not here.
 * @since 3.1.0
 */
@ApiStatus.Internal
public interface IsekaiPlatform {

    /**
     * The server currently accepting work, or {@code null} outside a server context
     * (datagen, unit tests, the client's main menu, early mod construction).
     *
     * <p>This is the single source for the old {@code ServerLifecycleHooks#getCurrentServer()}
     * call sites. Callers treat {@code null} as "cannot act yet" and return; none of them may
     * assume a server exists.
     */
    @Nullable
    MinecraftServer currentServer();

    /**
     * Whether the mod with this id is present in the running instance.
     *
     * <p>Used by datapack predicates that gate content on a companion mod
     * ({@code mod_loaded}); the id is the declared mod id, not a class name.
     */
    boolean isModLoaded(String modId);

    /**
     * Whether this process is a client, i.e. whether client-only hooks may run.
     *
     * <p>Dedicated servers and the headless GameTest server answer {@code false}.
     */
    boolean isClientDist();

    /**
     * Send the atmosphere payload to one player, skipping any whose connection never
     * negotiated the optional channel.
     *
     * <p>The channel is optional by contract, so an implementation must not raise when the
     * client is vanilla or simply lacks Isekai API: that player keeps vanilla colours and the
     * connection is unaffected. The "has channel" test is loader-specific (it lives on the
     * loader's packet listener), which is why the whole send is here rather than in
     * {@code AtmosphereSyncServer}.
     */
    void sendAtmosphereSync(ServerPlayer player, AtmosphereSyncPayload payload);

    /**
     * The biome's <em>original</em> (pre-biome-modifier) generation settings.
     *
     * <p>The snapshot scanner indexes "what was originally there" from this view, so
     * the answer must stay stable regardless of when the scan runs relative to the
     * loader's modifier pass. That notion is loader-specific (NeoForge keeps the
     * original {@code BiomeInfo} beside the modified one), which is why it sits
     * behind the SPI instead of reading the biome's live settings.
     *
     * <p>Default implementations throw: a loader that cannot supply the original
     * view must fail loudly at scan time rather than index the wrong settings.
     */
    default BiomeGenerationSettings originalGenerationSettings(Biome biome) {
        throw new IllegalStateException(
                "no originalGenerationSettings implementation installed on this platform");
    }

    /**
     * Rebuild a generator's feature-steps supplier from the biome source it
     * carries <em>now</em>. Vanilla builds that supplier once, from the
     * constructor-time source's possible biomes, so after the coexistence
     * applier swaps a source (or extends its climate table) the old supplier
     * would keep sorting decoration for the pre-edit biome set.
     *
     * <p>The default installs a Guava-memoized supplier reading
     * {@code generator.getBiomeSource()} at evaluation time. NeoForge
     * overrides this because its {@code ChunkGenerator} stores the supplier
     * as a {@code Lazy} and casts to that type in
     * {@code refreshFeaturesPerStep()} — installing a memoized supplier there
     * would break every later refresh with a {@code ClassCastException}.
     * @since 3.1.0
     */
    default void refreshFeaturesPerStep(ChunkGenerator generator) {
        var access = (ChunkGeneratorBiomeSourceAccessor) (Object) generator;
        access.isekai$setFeaturesPerStep(Suppliers.memoize(() ->
                FeatureSorter.buildFeaturesPerStep(
                        List.copyOf(generator.getBiomeSource().possibleBiomes()),
                        holder -> holder.value().getGenerationSettings().features(), true)));
    }
}
