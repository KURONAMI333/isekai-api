package com.kuronami.isekaiapi.platform.forge;

import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.survey.BiomeSurveyRun;
import com.kuronami.isekaiapi.survey.BlockSurveyRun;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.ApiStatus;

/**
 * Forge event wiring for the survey runners: end-of-tick stepping for
 * {@link BlockSurveyRun} and slot cleanup for both runners on server stop.
 *
 * <p>The runners themselves stay loader-neutral so another loader's adapter can call the same
 * {@code tick(MinecraftServer)} / {@code onServerStopped(MinecraftServer)} methods.
 * @since 3.1.0
 */
@ApiStatus.Internal
@Mod.EventBusSubscriber(modid = IsekaiApi.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ForgeSurveyEvents {

    private ForgeSurveyEvents() {}

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            BlockSurveyRun.tick(event.getServer());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        BlockSurveyRun.onServerStopped(event.getServer());
        BiomeSurveyRun.onServerStopped(event.getServer());
    }
}
