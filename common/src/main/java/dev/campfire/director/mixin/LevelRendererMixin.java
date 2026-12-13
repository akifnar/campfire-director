package dev.campfire.director.mixin;

import dev.campfire.director.DirectorClient;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Start of every rendered world frame (where Fabric's WorldRenderEvents.START fires). */
@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void director$frameStart(CallbackInfo ci) {
        DirectorClient.onFrameStart();
    }
}
