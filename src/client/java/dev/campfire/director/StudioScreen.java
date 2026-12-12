package dev.campfire.director;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The camera panel (J). Only widgets, no custom drawing, so it ports easily between versions. */
public class StudioScreen extends Screen {
    private StringWidget status;

    public StudioScreen() {
        super(Component.literal("Campfire Director"));
    }

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        int w = 150, h = 20, gap = 3, left = width / 2 - w - gap / 2, right = width / 2 + gap / 2;
        int total = 12 + 14 + 8 * (h + gap) + 2 * 6; // title, status, 8 button rows, 2 section breaks
        int y = Math.max(4, (height - total) / 2);

        StringWidget heading = addRenderableWidget(new StringWidget(width / 2 - font.width(title) / 2, y, font.width(title), 12, title, font));
        y += 12;
        status = addRenderableWidget(new StringWidget(0, y, width, 12, Component.empty(), font));
        y += 14;

        addRenderableWidget(Button.builder(Component.literal("Add point here"), b -> { Studio.addPoint(mc); refresh(); }).bounds(left, y, w, h).build());
        addRenderableWidget(Button.builder(Component.literal("Undo last point"), b -> {
            if (!Studio.points.isEmpty()) Studio.points.remove(Studio.points.size() - 1);
            refresh();
        }).bounds(right, y, w, h).build());
        y += h + gap;
        addRenderableWidget(Button.builder(Component.literal("Clear points"), b -> { Studio.points.clear(); refresh(); }).bounds(left, y, w, h).build());
        addRenderableWidget(Button.builder(previewLabel(), b -> { Studio.preview = !Studio.preview; b.setMessage(previewLabel()); }).bounds(right, y, w, h).build());
        y += h + gap;
        addRenderableWidget(Button.builder(videoLabel(), b -> { Studio.previewInVideo = !Studio.previewInVideo; b.setMessage(videoLabel()); }).bounds(right, y, w, h).build());
        addRenderableWidget(new AbstractSliderButton(left, y, w, h, Component.empty(), (Studio.seconds - 2) / 58.0) {
            { updateMessage(); }
            @Override protected void updateMessage() { setMessage(Component.literal("Length: " + (int) Studio.seconds + " s")); }
            @Override protected void applyValue() { Studio.seconds = Math.round(2 + value * 58); }
        });
        y += h + gap + 6;

        addRenderableWidget(Button.builder(Component.literal("▶ Play path"), b -> { if (Studio.play(false)) onClose(); else refresh(); }).bounds(left, y, w, h).build());
        addRenderableWidget(Button.builder(Component.literal("● Play and record"), b -> { if (Studio.play(true)) onClose(); else refresh(); }).bounds(right, y, w, h).build());
        y += h + gap;
        addRenderableWidget(Button.builder(Component.literal("Orbit around me"), b -> { Studio.orbitMe(mc, false); onClose(); }).bounds(left, y, w, h).build());
        addRenderableWidget(Button.builder(Component.literal("Orbit and record"), b -> { Studio.orbitMe(mc, true); onClose(); }).bounds(right, y, w, h).build());
        y += h + gap;
        addRenderableWidget(Button.builder(Component.literal("■ Stop camera"), b -> { Studio.stop(); refresh(); }).bounds(left, y, w, h).build());
        addRenderableWidget(Button.builder(hudLabel(mc), b -> { mc.gui.hud.toggle(); b.setMessage(hudLabel(mc)); }).bounds(right, y, w, h).build());
        y += h + gap + 6;

        addRenderableWidget(Button.builder(Component.literal("Copy AI setup command"), b -> {
            mc.keyboardHandler.setClipboard(Studio.SETUP_COMMAND);
            b.setMessage(Component.literal("Copied! Paste it in a terminal"));
        }).bounds(left, y, w * 2 + gap, h).build());
        y += h + gap;
        addRenderableWidget(Button.builder(Component.literal("Open recordings folder"), b -> {
            Studio.openFolder(Config.workDir().resolve("recordings"));
        }).bounds(left, y, w, h).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(right, y, w, h).build());
        refresh();
    }

    private static Component videoLabel() { return Component.literal("Path in video: " + (Studio.previewInVideo ? "shown" : "hidden")); }

    private static Component previewLabel() { return Component.literal("Path preview: " + (Studio.preview ? "on" : "off")); }

    private static Component hudLabel(Minecraft mc) { return Component.literal("HUD: " + (mc.gui.hud.isHidden() ? "hidden" : "shown")); }

    private void refresh() {
        int n = Studio.points.size();
        String hint = n == 0 ? "Fly to a spot, look where the shot starts, then Add point."
                : n == 1 ? "1 point. Add at least one more."
                : n + " points. Press Play, or add more.";
        status.setMessage(Component.literal(hint));
        int tw = font.width(status.getMessage()); // 26.x StringWidget draws left-aligned, so size and center it
        status.setWidth(tw);
        status.setX(width / 2 - tw / 2);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
