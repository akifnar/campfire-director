package dev.campfire.director.forge;

import dev.campfire.director.DirectorClient;
import dev.campfire.director.Studio;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

/** Forge entry point (client only): keys and start-up. Ticks, frames, chat and the path line come from mixins. */
@Mod("campfire_director")
public final class DirectorForge {
    public DirectorForge(FMLJavaModLoadingContext context) {
        if (FMLEnvironment.dist != Dist.CLIENT) return;
        var modBus = context.getModBusGroup();
        // keys are registered before client setup, so they are created here first
        RegisterKeyMappingsEvent.BUS.addListener(e -> {
            Studio.createKeys();
            Studio.KEYS.forEach(e::register);
        });
        FMLClientSetupEvent.getBus(modBus).addListener(e -> e.enqueueWork(DirectorClient::init));
    }
}
