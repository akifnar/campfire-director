package dev.campfire.director.mixin;

import dev.campfire.director.Director;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
    /** Lets held attack/use keys work while the window is in the background. */
    @Inject(method = "isMouseGrabbed", at = @At("HEAD"), cancellable = true)
    private void director$grabbed(CallbackInfoReturnable<Boolean> cir) {
        if (Director.puppet) cir.setReturnValue(true);
    }
}
