package dev.campfire.director.mixin;

import dev.campfire.director.Director;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatComponent.class)
public class ChatHideMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void director$hide(GuiGraphics g, int a, int b, int c, boolean d, CallbackInfo ci) {
        if (Director.hideChat || dev.campfire.director.Studio.directorScreenOpen()) ci.cancel();
    }
}
