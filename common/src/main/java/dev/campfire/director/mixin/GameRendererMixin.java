package dev.campfire.director.mixin;

import dev.campfire.director.Recorder;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void director$frame(CallbackInfo ci) {
        dev.campfire.director.DirectorClient.onFrame();
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void director$capture(CallbackInfo ci) {
        Recorder.frame();
    }
}
