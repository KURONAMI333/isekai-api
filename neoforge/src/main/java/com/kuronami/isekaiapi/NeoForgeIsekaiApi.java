package com.kuronami.isekaiapi;

import com.kuronami.isekaiapi.impl.wood.WoodSetHooks;
import com.kuronami.isekaiapi.network.AtmosphereSyncNetwork;
import com.kuronami.isekaiapi.platform.IsekaiPlatforms;
import com.kuronami.isekaiapi.platform.neoforge.NeoForgeIsekaiPlatform;
import com.kuronami.isekaiapi.platform.neoforge.NeoForgeRegistrations;
import com.kuronami.isekaiapi.platform.neoforge.NeoForgeWoodAuditor;
import com.kuronami.isekaiapi.validation.WoodAuditors;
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
        WoodAuditors.set(new NeoForgeWoodAuditor());
        NeoForgeRegistrations.register(modBus);
        WoodSetHooks.init(modBus);
        modBus.addListener(AtmosphereSyncNetwork::register);
    }
}
