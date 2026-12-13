package dev.campfire.director.forge;

import com.mojang.blaze3d.vertex.PoseStack;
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
    public DirectorForge(FMLJavaModLoadingContext context) {
        if (FMLEnvironment.dist != Dist.CLIENT) return;
        IEventBus modBus = context.getModEventBus();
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
        // Forge's getPoseStack() is the camera rotation, which the model-view matrix already applies here,
        // so draw from an identity pose like Fabric and NeoForge do (applying it again moves the line off-screen)
        PoseStack ps = new PoseStack();
        PathRenderer.render(ps, buffers, e.getCamera().getPosition());
        buffers.endBatch(RenderType.lines());
    }
}
