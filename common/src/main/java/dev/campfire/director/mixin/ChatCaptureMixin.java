package dev.campfire.director.mixin;

import dev.campfire.director.DirectorClient;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every chat or system message that reaches the chat box (action-bar overlays never get here). */
@Mixin(ChatComponent.class)
public class ChatCaptureMixin {
    @Inject(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V", at = @At("HEAD"))
    private void director$capture(Component msg, MessageSignature sig, GuiMessageTag tag, CallbackInfo ci) {
        DirectorClient.onChat(msg.getString());
    }
}
