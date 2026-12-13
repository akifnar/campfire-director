package dev.campfire.director;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * One jar for 26.2–26.4: up to 26.3 the widget and screen render methods also take (mouseX, mouseY, partialTick);
 * 26.4 dropped them. The UI classes implement both signatures. This finds the old Screen.extractRenderState for
 * a super call, which can't be written directly when compiling against 26.4.
 */
final class LegacyUi {
    static final MethodType OLD_RENDER = MethodType.methodType(void.class, GuiGraphicsExtractor.class, int.class, int.class, float.class);

    /** The old super.extractRenderState(g, mx, my, pt) for a screen class, or null on 26.4+. */
    static MethodHandle superRender(MethodHandles.Lookup lookup, Class<? extends Screen> caller) {
        try {
            return lookup.findSpecial(Screen.class, "extractRenderState", OLD_RENDER, caller);
        } catch (NoSuchMethodException | IllegalAccessException e) {
            return null;
        }
    }

    static void call(MethodHandle superRender, Screen self, GuiGraphicsExtractor g, int mx, int my, float pt) {
        try {
            superRender.invoke(self, g, mx, my, pt);
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    private LegacyUi() { }
}
