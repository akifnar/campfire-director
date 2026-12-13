package dev.campfire.director.neoforge;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.campfire.director.DirectorClient;
import dev.campfire.director.PathRenderer;
import dev.campfire.director.Studio;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/** NeoForge entry point (client only): keys, start-up and the path line. Ticks, frames and chat come from mixins. */
@Mod(value = "campfire_director", dist = Dist.CLIENT)
public class DirectorNeoForge {
    public DirectorNeoForge(IEventBus modBus) {
        // keys are registered before client setup, so they are created here first
        modBus.addListener(RegisterKeyMappingsEvent.class, e -> {
            Studio.createKeys();
            Studio.KEYS.forEach(e::register);
        });
        modBus.addListener(FMLClientSetupEvent.class, e -> e.enqueueWork(DirectorClient::init));
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, DirectorNeoForge::renderPath);
    }

    private static void renderPath(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        PoseStack ps = e.getPoseStack();
        PathRenderer.render(ps, buffers, e.getCamera().getPosition());
        buffers.endBatch(RenderType.lines());
    }
}
