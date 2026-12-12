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

        addRenderableWidget(new StringWidget(0, y, width, 12, title, font));
        y += 12;
        status = addRenderableWidget(new StringWidget(0, y, width, 12, Component.empty(), font));
        y += 14;

        addRenderableWidget(Button.builder(Component.literal("Add key here"), b -> { Editor.addKeyAtEnd(Studio.camera(mc)); refresh(); }).bounds(left, y, w, h).build());
        addRenderableWidget(Button.builder(Component.literal("Undo last key"), b -> { Editor.removeLast(); refresh(); }).bounds(right, y, w, h).build());
        y += h + gap;
        addRenderableWidget(Button.builder(Component.literal("Clear shot"), b -> { Editor.clear(); refresh(); }).bounds(left, y, w, h).build());
        addRenderableWidget(Button.builder(previewLabel(), b -> { Studio.preview = !Studio.preview; b.setMessage(previewLabel()); }).bounds(right, y, w, h).build());
        y += h + gap;
        addRenderableWidget(new AbstractSliderButton(left, y, w, h, Component.empty(), (Studio.length - 2) / 58.0) {
            { updateMessage(); }
            @Override protected void updateMessage() { setMessage(Component.literal("Length: " + (int) Studio.length + " s")); }
            @Override protected void applyValue() { Studio.length = Math.round(2 + value * 58); Editor.setLength(Studio.length); refresh(); }
        });
        addRenderableWidget(Button.builder(videoLabel(), b -> { Studio.previewInVideo = !Studio.previewInVideo; b.setMessage(videoLabel()); }).bounds(right, y, w, h).build());
        y += h + gap;
        addRenderableWidget(Button.builder(templateLabel(), b -> {
            Studio.template = (Studio.template + 1) % Templates.NAMES.size();
            b.setMessage(templateLabel());
            b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(Templates.describe(Templates.NAMES.get(Studio.template)))));
        }).tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(Templates.describe(Templates.NAMES.get(Studio.template))))).bounds(left, y, w, h).build());
        addRenderableWidget(Button.builder(Component.literal("Use template"), b -> {
            double[] subject = Studio.subject(mc);
            if (subject == null) return;
            Editor.loadTemplate(Templates.NAMES.get(Studio.template), subject, Studio.camera(mc), Studio.length, 1);
            refresh();
        }).tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Frames the block you look at, or you if you look at the sky."))).bounds(right, y, w, h).build());
        y += h + gap + 6;

        addRenderableWidget(Button.builder(Component.literal("▶ Play"), b -> start(false)).bounds(left, y, w, h).build());
        addRenderableWidget(Button.builder(Component.literal("● Play and record"), b -> start(true)).bounds(right, y, w, h).build());
        y += h + gap;
        addRenderableWidget(Button.builder(Component.literal("Timeline editor…"), b -> Studio.openTimeline(mc)).bounds(left, y, w, h).build());
        addRenderableWidget(Button.builder(Component.literal("■ Stop camera"), b -> { Studio.stop(); refresh(); }).bounds(right, y, w, h).build());
        y += h + gap + 6;

        addRenderableWidget(Button.builder(hudLabel(mc), b -> { mc.options.hideGui = !mc.options.hideGui; b.setMessage(hudLabel(mc)); }).bounds(left, y, w, h).build());
        addRenderableWidget(Button.builder(Component.literal("Copy AI setup command"), b -> {
            mc.keyboardHandler.setClipboard(Studio.SETUP_COMMAND);
            b.setMessage(Component.literal("Copied! Paste in a terminal"));
        }).bounds(right, y, w, h).build());
        y += h + gap;
        addRenderableWidget(Button.builder(Component.literal("Open recordings folder"), b -> Studio.openFolder(Config.workDir().resolve("recordings"))).bounds(left, y, w, h).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(right, y, w, h).build());
        refresh();
    }

    private void start(boolean record) {
        String err = Editor.play(record, false);
        if (err == null) onClose(); else status.setMessage(Component.literal(err));
    }

    private static Component templateLabel() { return Component.literal("Template: " + Templates.NAMES.get(Studio.template)); }

    private static Component videoLabel() { return Component.literal("Path in video: " + (Studio.previewInVideo ? "shown" : "hidden")); }

    private static Component previewLabel() { return Component.literal("Path preview: " + (Studio.preview ? "on" : "off")); }

    private static Component hudLabel(Minecraft mc) { return Component.literal("HUD: " + (mc.options.hideGui ? "hidden" : "shown")); }

    private void refresh() {
        status.setMessage(Component.literal(Editor.summary()));
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
