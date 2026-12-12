package dev.campfire.director;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * The timeline editor. The world stays visible above a bottom bar with the time track, playback
 * buttons, the selected key's settings (zoom, tilt, speed) and the shot's settings.
 */
public class TimelineScreen extends Screen {
    private StringWidget info;
    private int lastSelected = Integer.MIN_VALUE;

    public TimelineScreen() {
        super(Component.literal("Timeline"));
    }

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        int m = 6, gap = 2, h = 18, full = width - 2 * m;
        int y = height - m - 16;
        addRenderableWidget(new TimelineWidget(m, y, full, 16, this::changed));

        // playback row
        y -= h + gap + 2;
        int bw = (full - 6 * gap) / 7;
        int x = m;
        addRenderableWidget(Button.builder(Component.literal("◀ Key"), b -> jump(-1)).bounds(x, y, bw, h).build()); x += bw + gap;
        addRenderableWidget(Button.builder(Component.literal("▶ Play"), b -> play(false)).bounds(x, y, bw, h).build()); x += bw + gap;
        addRenderableWidget(Button.builder(Component.literal("● Record"), b -> play(true)).bounds(x, y, bw, h).build()); x += bw + gap;
        addRenderableWidget(Button.builder(Component.literal("■ Stop"), b -> { Studio.stop(); changed(); }).bounds(x, y, bw, h).build()); x += bw + gap;
        addRenderableWidget(Button.builder(Component.literal("Key ▶"), b -> jump(1)).bounds(x, y, bw, h).build()); x += bw + gap;
        addRenderableWidget(Button.builder(Component.literal("+ Key"), b -> {
            Editor.stopPreview();
            Studio.say(Component.literal("Fly to the spot, then press K to set a key at " + String.format(Locale.ROOT, "%.1f", Editor.playhead) + " s."));
            onClose();
        }).bounds(x, y, bw, h).build()); x += bw + gap;
        addRenderableWidget(Button.builder(Component.literal("Delete key"), b -> { Editor.removeSelected(); changed(); rebuildWidgets(); }).bounds(x, y, full - (x - m), h).build());

        // selected key row
        y -= h + gap;
        Shot.Key k = Editor.selectedKey();
        int kw = (full - 3 * gap) / 4;
        x = m;
        info = addRenderableWidget(new StringWidget(x, y, kw, h, Component.empty(), font));
        x += kw + gap;
        if (k != null) {
            addRenderableWidget(new AbstractSliderButton(x, y, kw, h, Component.empty(), k.fov <= 0 ? 0 : (k.fov - 10) / 120.0) {
                { updateMessage(); }
                @Override protected void updateMessage() { setMessage(Component.literal(k.fov <= 0 ? "Zoom: normal" : String.format(Locale.ROOT, "Zoom: %.0f°", k.fov))); }
                @Override protected void applyValue() { k.fov = value < 0.01 ? 0 : Math.round(10 + value * 120); Editor.previewAt(k.t); }
            });
            x += kw + gap;
            addRenderableWidget(new AbstractSliderButton(x, y, kw, h, Component.empty(), (k.roll + 60) / 120.0) {
                { updateMessage(); }
                @Override protected void updateMessage() { setMessage(Component.literal(String.format(Locale.ROOT, "Tilt: %.0f°", k.roll))); }
                @Override protected void applyValue() { k.roll = Math.round(value * 120 - 60); if (Math.abs(k.roll) < 2) k.roll = 0; Editor.previewAt(k.t); }
            });
            x += kw + gap;
            addRenderableWidget(Button.builder(Component.literal("Speed: " + Editor.easeLabel(k.ease)), b -> {
                Editor.cycleEase();
                b.setMessage(Component.literal("Speed: " + Editor.easeLabel(Editor.selectedKey() == null ? null : Editor.selectedKey().ease)));
            }).bounds(x, y, full - (x - m), h).build());
        } else {
            addRenderableWidget(new StringWidget(x, y, full - (x - m), h, Component.literal("Click a key marker to edit its zoom, tilt and speed."), font));
        }

        // shot row
        y -= h + gap;
        x = m;
        int sw = (full - 4 * gap) / 5;
        addRenderableWidget(Button.builder(lookLabel(), b -> { cycleLook(mc); b.setMessage(lookLabel()); }).bounds(x, y, sw, h).build()); x += sw + gap;
        addRenderableWidget(new AbstractSliderButton(x, y, sw, h, Component.empty(), Editor.shot.shake) {
            { updateMessage(); }
            @Override protected void updateMessage() { setMessage(Component.literal(Editor.shot.shake < 0.01 ? "Shake: off" : String.format(Locale.ROOT, "Shake: %.0f%%", Editor.shot.shake * 100))); }
            @Override protected void applyValue() { Editor.shot.shake = value < 0.01 ? 0 : value; }
        }); x += sw + gap;
        addRenderableWidget(Button.builder(smoothLabel(), b -> { Editor.shot.smoothEnds = !Editor.shot.smoothEnds; b.setMessage(smoothLabel()); }).bounds(x, y, sw, h).build()); x += sw + gap;
        addRenderableWidget(Button.builder(Component.literal("Save shot"), b -> {
            try {
                if (Editor.shot.name == null || Editor.shot.name.equals("shot")) Editor.shot.name = "shot-" + System.currentTimeMillis() / 1000;
                Editor.shot.save();
                b.setMessage(Component.literal("Saved " + Editor.shot.name));
            } catch (Exception e) { b.setMessage(Component.literal("Save failed")); }
        }).bounds(x, y, sw, h).build()); x += sw + gap;
        addRenderableWidget(Button.builder(Component.literal("Back"), b -> { Editor.stopPreview(); Studio.openPanel(mc); }).bounds(x, y, full - (x - m), h).build());

        changed();
    }

    private static Component lookLabel() {
        Shot s = Editor.shot;
        return Component.literal("Look at: " + (s.lookAtEntity != null ? (s.lookAtEntity.equals("@self") ? "me" : s.lookAtEntity) : s.lookAtPoint != null ? "point" : "free"));
    }

    private static Component smoothLabel() { return Component.literal("Ease ends: " + (Editor.shot.smoothEnds ? "on" : "off")); }

    /** free → the block you look at → you → free. */
    private void cycleLook(Minecraft mc) {
        Shot s = Editor.shot;
        if (s.lookAtPoint == null && s.lookAtEntity == null) { Editor.stopPreview(); s.lookAtPoint = Studio.subject(mc); }
        else if (s.lookAtPoint != null) { s.lookAtPoint = null; s.lookAtEntity = "@self"; }
        else s.lookAtEntity = null;
        if (Director.scrubbing()) Editor.previewAt(Editor.playhead);
    }

    private void jump(int dir) {
        var keys = Editor.shot.keys;
        if (keys.isEmpty()) return;
        int i = Editor.selected;
        if (i < 0) {
            i = 0;
            for (int j = 0; j < keys.size(); j++) if (keys.get(j).t <= Editor.playhead) i = j;
            if (dir > 0 && keys.get(i).t <= Editor.playhead && i < keys.size() - 1) i++;
        } else i = Math.max(0, Math.min(keys.size() - 1, i + dir));
        Editor.selected = i;
        Editor.previewAt(keys.get(i).t);
        changed();
    }

    private void play(boolean record) {
        String err = Editor.play(record, true);
        if (err != null) Studio.say(Component.literal(err));
        changed();
    }

    /** Refreshes labels; rebuilds the key row when the selection changed. */
    private void changed() {
        if (Editor.selected != lastSelected && lastSelected != Integer.MIN_VALUE) {
            lastSelected = Editor.selected;
            rebuildWidgets();
            return;
        }
        lastSelected = Editor.selected;
        Shot.Key k = Editor.selectedKey();
        String t = k != null ? String.format(Locale.ROOT, "Key %d at %.1f s", Editor.selected + 1, k.t)
                : String.format(Locale.ROOT, "%.1f / %.1f s", Editor.playhead, Editor.shot.duration());
        if (info != null) info.setMessage(Component.literal(t));
    }

    @Override
    public void tick() { changed(); }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        // keep the world sharp: only darken the bar at the bottom
        g.fill(0, height - 4 * 20 - 16, width, height, 0x90000000);
    }

    @Override
    public void onClose() {
        Editor.stopPreview();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
