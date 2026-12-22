package com.kuronami.isekaiapi;

import com.kuronami.isekaiapi.network.AtmosphereSyncNetwork;
import com.kuronami.isekaiapi.platform.IsekaiPlatforms;
import com.kuronami.isekaiapi.platform.neoforge.NeoForgeIsekaiPlatform;
import com.kuronami.isekaiapi.platform.neoforge.NeoForgeRegistrations;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

@Mod(IsekaiApi.MODID)
public final class NeoForgeIsekaiApi {

    public NeoForgeIsekaiApi(IEventBus modBus, ModContainer container) {
        String version = container.getModInfo().getVersion().toString();
        IsekaiApi.setVersion(version);
        IsekaiApi.LOGGER.info("[Isekai] loading v{}", version);
        // Install the loader platform before anything below can ask for the server / mod list.
        IsekaiPlatforms.set(new NeoForgeIsekaiPlatform());
        NeoForgeRegistrations.register(modBus);
        modBus.addListener(AtmosphereSyncNetwork::register);
    }
}
