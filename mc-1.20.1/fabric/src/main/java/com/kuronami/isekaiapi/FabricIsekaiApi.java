package com.kuronami.isekaiapi;

import com.kuronami.isekaiapi.command.sub.DumpCommand;
import com.kuronami.isekaiapi.command.sub.FitCommand;
import com.kuronami.isekaiapi.command.sub.PreviewCommand;
import com.kuronami.isekaiapi.command.sub.QueryCommand;
import com.kuronami.isekaiapi.command.sub.ReloadCommand;
import com.kuronami.isekaiapi.command.sub.StatsCommand;
import com.kuronami.isekaiapi.command.sub.SurveyCommand;
import com.kuronami.isekaiapi.command.sub.ValidateCommand;
import com.kuronami.isekaiapi.command.sub.VersionCommand;
import com.kuronami.isekaiapi.fabric.FabricWorldshapeRunner;
import com.kuronami.isekaiapi.lifecycle.IsekaiInjectionReloadListener;
import com.kuronami.isekaiapi.lifecycle.IsekaiReloadListener;
import com.kuronami.isekaiapi.network.AtmosphereSyncPayload;
import com.kuronami.isekaiapi.network.AtmosphereSyncCache;
import com.kuronami.isekaiapi.network.AtmosphereSyncServer;
import com.kuronami.isekaiapi.platform.IsekaiPlatforms;
import com.kuronami.isekaiapi.platform.fabric.FabricIsekaiPlatform;
import com.kuronami.isekaiapi.platform.fabric.FabricRegistrations;
import com.kuronami.isekaiapi.survey.BlockSurveyRun;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.server.packs.PackType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.Commands;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.ApiStatus;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Fabric entrypoint, mirroring {@code ForgeIsekaiApi}'s construction order:
 * publish the version, install the platform, populate the registries, register
 * the atmosphere channel, then wire the reload listeners, lifecycle hooks,
 * atmosphere triggers, and the {@code /isekai} command tree. The worldshape
 * application itself lives in {@link FabricWorldshapeRunner}.
 * @since 3.1.0
 */
@ApiStatus.Internal
public final class FabricIsekaiApi implements ModInitializer {

    @Override
    public void onInitialize() {
        String version = FabricLoader.getInstance().getModContainer(IsekaiApi.MODID)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
        IsekaiApi.setVersion(version);
        IsekaiApi.LOGGER.info("[Isekai] loading v{}", version);

        var platform = new FabricIsekaiPlatform();
        IsekaiPlatforms.set(platform);

        FabricRegistrations.registerAll();

        ServerPlayNetworking.registerGlobalReceiver(AtmosphereSyncPayload.CHANNEL,
                (server, player, handler, buf, sender) -> server.execute(
                        () -> AtmosphereSyncCache.accept(AtmosphereSyncPayload.decode(buf))));

        var reloadHelper = ResourceManagerHelper.get(PackType.SERVER_DATA);
        reloadHelper.registerReloadListener(
                identifiable(IsekaiReloadListener.forSingleLayer(), id("worldshape_reload")));
        reloadHelper.registerReloadListener(
                identifiable(IsekaiReloadListener.forLayered(), id("layered_worldshape_reload")));
        reloadHelper.registerReloadListener(
                identifiable(IsekaiInjectionReloadListener.create(), id("injection_reload")));
        IsekaiApi.LOGGER.info("[Isekai] reload listeners registered: {} + {} + {}",
                IsekaiReloadListener.WORLDSHAPE_DIR, IsekaiReloadListener.LAYERED_DIR,
                IsekaiInjectionReloadListener.INJECTION_DIR);

        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            platform.setCurrentServer(server);
            FabricWorldshapeRunner.runPass(server);
        });
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            FabricWorldshapeRunner.runPass(server);
            FabricWorldshapeRunner.warnUnboundBiomeSources(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> platform.setCurrentServer(null));
        ServerLifecycleEvents.SERVER_STOPPED.register(FabricWorldshapeRunner::cleanup);
        // Drive queued blocks surveys one slice per tick (mirrors ForgeSurveyEvents).
        ServerTickEvents.END_SERVER_TICK.register(BlockSurveyRun::tick);
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register(FabricWorldshapeRunner::onDatapackReload);
        ServerWorldEvents.LOAD.register((server, level) -> FabricWorldshapeRunner.bindSeed(level));

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                AtmosphereSyncServer.sync(handler.player));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) ->
                AtmosphereSyncServer.sync(player));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) ->
                AtmosphereSyncServer.sync(newPlayer));

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("isekai")
                    .requires(src -> src.hasPermission(2))
                    .then(VersionCommand.build())
                    .then(ReloadCommand.build())
                    .then(StatsCommand.build())
                    .then(QueryCommand.build())
                    .then(ValidateCommand.build())
                    .then(PreviewCommand.build())
                    .then(DumpCommand.build())
                    .then(SurveyCommand.build(registryAccess))
                    .then(FitCommand.build()));
            IsekaiApi.LOGGER.info("[Isekai] commands registered: /isekai version|reload|stats|query|validate|preview|dump|survey|fit");
        });
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(IsekaiApi.MODID, path);
    }

    /** Wrap a common reload listener with the Fabric identity the resource helper requires. */
    private static IdentifiableResourceReloadListener identifiable(
            PreparableReloadListener delegate, ResourceLocation id) {
        return new IdentifiableResourceReloadListener() {
            @Override
            public CompletableFuture<Void> reload(PreparableReloadListener.PreparationBarrier stage,
                                                  ResourceManager resourceManager,
                                                  ProfilerFiller preparationsProfiler,
                                                  ProfilerFiller reloadProfiler,
                                                  Executor backgroundExecutor,
                                                  Executor gameExecutor) {
                return delegate.reload(stage, resourceManager, preparationsProfiler, reloadProfiler,
                        backgroundExecutor, gameExecutor);
            }

            @Override
            public ResourceLocation getFabricId() {
                return id;
            }
        };
    }
}
