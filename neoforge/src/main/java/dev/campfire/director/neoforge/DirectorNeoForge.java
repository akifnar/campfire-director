package dev.campfire.director.neoforge;

import dev.campfire.director.DirectorClient;
import dev.campfire.director.Studio;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

/** NeoForge entry point (client only): keys and start-up. Ticks, frames, chat and the path line come from mixins. */
@Mod(value = "campfire_director", dist = Dist.CLIENT)
public class DirectorNeoForge {
    public DirectorNeoForge(IEventBus modBus) {
        // keys are registered before client setup, so they are created here first
        modBus.addListener(RegisterKeyMappingsEvent.class, e -> {
            Studio.createKeys();
            Studio.KEYS.forEach(e::register);
        });
        modBus.addListener(FMLClientSetupEvent.class, e -> e.enqueueWork(DirectorClient::init));
    }
}
