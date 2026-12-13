package dev.campfire.director.mixin;

import dev.campfire.director.Director;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow protected abstract void setPosition(double x, double y, double z);
    @Shadow protected abstract void setRotation(float yRot, float xRot);
    @Shadow @org.spongepowered.asm.mixin.Final private org.joml.Quaternionf rotation;

    @Inject(method = "setup", at = @At("TAIL"))
    private void director$override(BlockGetter level, Entity entity, boolean detached, boolean mirror, float partialTick, CallbackInfo ci) {
        double[] p = Director.cameraPose(partialTick);
        if (p == null) return;
        setRotation((float) p[3], (float) p[4]);
        if (Director.roll != 0) rotation.rotateZ((float) Math.toRadians(Director.roll));
        setPosition(p[0], p[1], p[2]);
    }

    @Inject(method = "isDetached", at = @At("HEAD"), cancellable = true)
    private void director$detached(CallbackInfoReturnable<Boolean> cir) {
        if (Director.overrideActive() && Director.showPlayer) cir.setReturnValue(true);
    }
}
