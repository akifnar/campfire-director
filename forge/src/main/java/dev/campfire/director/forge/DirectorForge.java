package dev.campfire.director.forge;

import dev.campfire.director.DirectorClient;
import dev.campfire.director.PathRenderer;
import dev.campfire.director.Studio;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

/** Forge entry point (client only): keys, start-up and the path line. Ticks, frames and chat come from mixins. */
@Mod("campfire_director")
public class DirectorForge {
    // No-arg constructor + FMLJavaModLoadingContext.get(): the only form every Forge 47.x and NeoForge 1.20.1 accepts
    // (the injected-context constructor needs a newer Forge and fails with "Could not find mod constructor")
    @SuppressWarnings("removal")
    public DirectorForge() {
        if (FMLEnvironment.dist != Dist.CLIENT) return;
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            Studio.createKeys();
            Studio.KEYS.forEach(e::register);
        });
        modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(DirectorClient::init));
        MinecraftForge.EVENT_BUS.addListener(DirectorForge::renderPath);
    }

    private static void renderPath(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        // 1.20.1: the camera rotation lives only in getPoseStack() (1.21+ moved it into the model-view matrix),
        // so the path must be drawn with Forge's pose stack here
        PathRenderer.render(e.getPoseStack(), buffers, e.getCamera().getPosition());
        buffers.endBatch(RenderType.lines());
    }
}
