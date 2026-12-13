package dev.campfire.director.mixin;

import dev.campfire.director.DirectorClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** End of every client tick, the same point as Fabric's END_CLIENT_TICK, on every loader. */
@Mixin(Minecraft.class)
public class MinecraftTickMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void director$endTick(CallbackInfo ci) {
        DirectorClient.onEndTick((Minecraft) (Object) this);
    }
}
