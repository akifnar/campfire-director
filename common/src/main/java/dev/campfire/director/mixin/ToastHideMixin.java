package dev.campfire.director.mixin;

import dev.campfire.director.Director;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ToastManager.class)
public class ToastHideMixin {
    // matches every extractRenderState overload; signatures differ between 26.x releases, and a miss must not crash the game
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true, require = 0)
    private void director$hide(CallbackInfo ci) {
        if (Director.hideChat || dev.campfire.director.Studio.directorScreenOpen()) ci.cancel();
    }
}
