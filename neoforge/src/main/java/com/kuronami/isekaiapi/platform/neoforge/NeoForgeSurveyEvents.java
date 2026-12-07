package com.kuronami.isekaiapi.platform.neoforge;

import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.survey.BiomeSurveyRun;
import com.kuronami.isekaiapi.survey.BlockSurveyRun;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.ApiStatus;

/**
 * NeoForge event wiring for the survey runners: end-of-tick stepping for
 * {@link BlockSurveyRun} and slot cleanup for both runners on server stop.
 *
 * <p>The runners themselves stay loader-neutral so another loader's adapter can call the same
 * {@code tick(MinecraftServer)} / {@code onServerStopped(MinecraftServer)} methods.
 * @since 3.1.0
 */
@ApiStatus.Internal
@EventBusSubscriber(modid = IsekaiApi.MODID)
public final class NeoForgeSurveyEvents {

    private NeoForgeSurveyEvents() {}

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        BlockSurveyRun.tick(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        BlockSurveyRun.onServerStopped(event.getServer());
        BiomeSurveyRun.onServerStopped(event.getServer());
    }
}
