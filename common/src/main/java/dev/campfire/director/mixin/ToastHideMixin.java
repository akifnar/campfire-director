package dev.campfire.director.mixin;

import dev.campfire.director.Director;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ToastComponent.class)
public class ToastHideMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void director$hide(GuiGraphics g, CallbackInfo ci) {
        if (Director.hideChat || dev.campfire.director.Studio.directorScreenOpen()) ci.cancel();
    }
}
