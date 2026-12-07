package com.kuronami.isekaiapi;

import com.kuronami.isekaiapi.network.AtmosphereSyncNetwork;
import com.kuronami.isekaiapi.platform.IsekaiPlatforms;
import com.kuronami.isekaiapi.platform.forge.ForgeIsekaiPlatform;
import com.kuronami.isekaiapi.platform.forge.ForgeRegistrations;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(IsekaiApi.MODID)
public final class ForgeIsekaiApi {

    public ForgeIsekaiApi() {
        // Forge 1.20.1 constructs @Mod classes through a public no-arg constructor only
        // (NeoForge's bus/container injection does not exist here).
        FMLJavaModLoadingContext context = FMLJavaModLoadingContext.get();
        IEventBus modBus = context.getModEventBus();
        ModContainer container = net.minecraftforge.fml.ModLoadingContext.get().getActiveContainer();
        String version = container.getModInfo().getVersion().toString();
        IsekaiApi.setVersion(version);
        IsekaiApi.LOGGER.info("[Isekai] loading v{}", version);
        // Install the loader platform before anything below can ask for the server / mod list.
        IsekaiPlatforms.set(new ForgeIsekaiPlatform());
        ForgeRegistrations.register(modBus);
        AtmosphereSyncNetwork.register();
    }
}
