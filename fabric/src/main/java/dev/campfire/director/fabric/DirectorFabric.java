package dev.campfire.director.fabric;

import dev.campfire.director.DirectorClient;
import dev.campfire.director.PathRenderer;
import dev.campfire.director.Studio;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

/** Fabric entry point: registers the keys and the path line; everything else is in the common code. */
public class DirectorFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        if (!DirectorClient.init()) return;
        Studio.KEYS.forEach(KeyBindingHelper::registerKeyBinding);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(ctx ->
                PathRenderer.render(ctx.matrixStack(), ctx.consumers(), ctx.camera().getPosition()));
    }
}
