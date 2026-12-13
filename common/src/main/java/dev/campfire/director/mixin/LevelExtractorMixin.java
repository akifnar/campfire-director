package dev.campfire.director.mixin;

import dev.campfire.director.PathRenderer;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** End of level extraction, where gizmos for this frame are still being collected (Fabric's END_EXTRACTION point). */
@Mixin(LevelExtractor.class)
public class LevelExtractorMixin {
    @Inject(method = "extract", at = @At("RETURN"))
    private void director$path(CallbackInfo ci) {
        PathRenderer.draw();
    }
}
