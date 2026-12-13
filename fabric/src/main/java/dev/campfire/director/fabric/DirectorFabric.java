package dev.campfire.director.fabric;

import dev.campfire.director.DirectorClient;
import dev.campfire.director.Studio;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

/** Fabric entry point: registers the keys; ticks, frames, chat and the path line come from shared mixins. */
public class DirectorFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        if (!DirectorClient.init()) return;
        Studio.KEYS.forEach(KeyMappingHelper::registerKeyMapping);
    }
}
