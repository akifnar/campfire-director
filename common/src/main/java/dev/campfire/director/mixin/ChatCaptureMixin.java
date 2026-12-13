package dev.campfire.director.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.campfire.director.DirectorClient;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Every chat or system message that reaches the chat box (action-bar overlays never get here). The private
 * addMessage's other parameters changed across 26.x, so only the message is captured, by type.
 */
@Mixin(ChatComponent.class)
public class ChatCaptureMixin {
    @Inject(method = "addMessage", at = @At("HEAD"), require = 0)
    private void director$capture(CallbackInfo ci, @Local(argsOnly = true) Component msg) {
        DirectorClient.onChat(msg.getString());
    }
}
