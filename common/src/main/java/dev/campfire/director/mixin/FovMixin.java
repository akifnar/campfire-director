package dev.campfire.director.mixin;

import dev.campfire.director.Director;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets a shot zoom: keyframes can set a field of view (dolly zoom, slow push-ins). On 26.x the camera owns the fov. */
@Mixin(Camera.class)
public class FovMixin {
    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true, require = 0)
    private void director$fov(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (Director.overrideActive() && Director.fov > 0) cir.setReturnValue((float) Director.fov);
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true, require = 0)
    private void director$getFov(CallbackInfoReturnable<Float> cir) {
        if (Director.overrideActive() && Director.fov > 0) cir.setReturnValue((float) Director.fov);
    }
}
