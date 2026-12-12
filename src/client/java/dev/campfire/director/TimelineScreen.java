package dev.campfire.director;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * The timeline editor. Most of the screen stays free to see the shot: a slim bar at the bottom holds the
 * time track and one row of controls; "More" opens shot settings and a coordinates field.
 */
public class TimelineScreen extends Screen {
    static final int ROW_H = 18, GAP = 3, MARGIN = 8, TRACK_H = 14;
    static boolean expanded = false;
    private int lastSelected = Integer.MIN_VALUE;
    private int barTop;
    private EditBox coords;

    public TimelineScreen() {
        super(Component.literal("Timeline"));
    }

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        int full = width - 2 * MARGIN;
        int y = height - MARGIN - TRACK_H;
        addRenderableWidget(new TimelineWidget(MARGIN, y, full, TRACK_H, this::changed));

        // main row: transport | selected key | add + more
        y -= ROW_H + GAP + 1;
        int x = MARGIN, s = 22;
        addRenderableWidget(new Flat.Button(x, y, s, ROW_H, () -> "|◀", b -> jump(-1), false)); x += s + 1;
        addRenderableWidget(new Flat.Button(x, y, s + 8, ROW_H, () -> Studio.shotActive ? "■" : "▶", b -> { if (Studio.shotActive) Studio.stop(); else play(false); }, false)); x += s + 9;
        addRenderableWidget(new Flat.Button(x, y, s + 8, ROW_H, () -> Studio.recordingShot ? "■" : "●", b -> { if (Studio.recordingShot) Studio.stop(); else play(true); }, true)); x += s + 9;
        addRenderableWidget(new Flat.Button(x, y, s, ROW_H, () -> "▶|", b -> jump(1), false)); x += s + GAP + 6;

        int rightW = 46 + 1 + 52;
        int keyW = full - (x - MARGIN) - rightW - GAP - 6;
        Shot.Key k = Editor.selectedKey();
        if (k != null) {
            int w3 = (keyW - 2 * GAP) / 3;
            addRenderableWidget(new Flat.Slider(x, y, w3, ROW_H, 0, 130, 1, () -> k.fov, v -> { k.fov = v < 10 ? 0 : v; Editor.previewAt(k.t); },
                    v -> v < 10 ? "Zoom: normal" : String.format(Locale.ROOT, "Zoom %.0f°", v))); x += w3 + GAP;
            addRenderableWidget(new Flat.Slider(x, y, w3, ROW_H, -60, 60, 1, () -> k.roll, v -> { k.roll = Math.abs(v) < 2 ? 0 : v; Editor.previewAt(k.t); },
                    v -> String.format(Locale.ROOT, "Tilt %.0f°", v))); x += w3 + GAP;
            addRenderableWidget(new Flat.Button(x, y, keyW - 2 * (w3 + GAP), ROW_H, () -> Editor.easeLabel(k.ease), b -> Editor.cycleEase(), false));
        }
        x = MARGIN + full - rightW;
        addRenderableWidget(new Flat.Button(x, y, 46, ROW_H, () -> "+ Key", b -> {
            Editor.stopPreview();
            Studio.say(Component.literal(String.format(Locale.ROOT, "Fly to the spot and press %s to set a key at %.1f s.", Studio.keyName(Studio.keyKey), Editor.playhead)));
            onClose();
        }, false)); x += 47;
        addRenderableWidget(new Flat.Button(x, y, 52, ROW_H, () -> expanded ? "Less ▾" : "More ▴", b -> { expanded = !expanded; rebuildWidgets(); }, false)
                .selectedWhen(() -> expanded));

        if (expanded) {
            // coordinates: edit the selected key, or add a key at the playhead
            y -= ROW_H + GAP;
            int bw = 70;
            coords = new EditBox(font, MARGIN + 1, y + 1, full - 2 * (bw + GAP) - 2, ROW_H - 2, Component.literal("Coordinates"));
            coords.setMaxLength(120);
            coords.setHint(Component.literal("x y z [yaw pitch]  e.g. 120 80 -40 90 15"));
            if (k != null) coords.setValue(String.format(Locale.ROOT, "%.1f %.1f %.1f %.1f %.1f", k.x, k.y, k.z, k.yaw, k.pitch));
            addRenderableWidget(coords);
            x = MARGIN + full - 2 * bw - GAP;
            addRenderableWidget(new Flat.Button(x, y, bw, ROW_H, () -> Editor.selectedKey() != null ? "Apply to key" : "Add at playhead", b -> applyCoords(), false));
            addRenderableWidget(new Flat.Button(x + bw + GAP, y, bw, ROW_H, () -> "Delete key", b -> { Editor.removeSelected(); rebuildWidgets(); }, false));

            // shot settings
            y -= ROW_H + GAP;
            int sw = (full - 4 * GAP) / 5;
            x = MARGIN;
            addRenderableWidget(new Flat.Button(x, y, sw, ROW_H, () -> "Look: " + StudioScreen.lookLabel(), b -> { Editor.stopPreview(); StudioScreen.cycleLook(mc); }, false)); x += sw + GAP;
            addRenderableWidget(new Flat.Slider(x, y, sw, ROW_H, 0, 1, 0.05, () -> Editor.shot.shake, v -> Editor.shot.shake = v,
                    v -> v < 0.01 ? "Shake: off" : String.format(Locale.ROOT, "Shake %.0f%%", v * 100))); x += sw + GAP;
            addRenderableWidget(new Flat.Button(x, y, sw, ROW_H, () -> "Ease ends: " + (Editor.shot.smoothEnds ? "on" : "off"), b -> Editor.shot.smoothEnds = !Editor.shot.smoothEnds, false)); x += sw + GAP;
            addRenderableWidget(new Flat.Button(x, y, sw, ROW_H, () -> "Save shot", b -> save(), false)); x += sw + GAP;
            addRenderableWidget(new Flat.Button(x, y, full - (x - MARGIN), ROW_H, () -> "◀ Panel", b -> { Editor.stopPreview(); Studio.openPanel(mc); }, false));
        } else {
            coords = null;
        }
        barTop = y - 14;
        lastSelected = Editor.selected;
    }

    /** "x y z [yaw pitch]": updates the selected key, or adds one at the playhead. */
    private void applyCoords() {
        if (coords == null) return;
        String[] p = coords.getValue().trim().split("[\\s,]+");
        try {
            if (p.length != 3 && p.length != 5) throw new NumberFormatException();
            double[] c = new double[5];
            for (int i = 0; i < p.length; i++) c[i] = Double.parseDouble(p[i]);
            Shot.Key k = Editor.selectedKey();
            if (p.length == 3) { c[3] = k != null ? k.yaw : Studio.camera(Minecraft.getInstance())[3]; c[4] = k != null ? k.pitch : Studio.camera(Minecraft.getInstance())[4]; }
            if (k != null) {
                k.x = c[0]; k.y = c[1]; k.z = c[2]; k.yaw = c[3]; k.pitch = c[4];
                Editor.shot.normalize();
            } else {
                Editor.setKeyAt(Editor.playhead, c);
            }
            Editor.previewAt(Editor.selectedKey() != null ? Editor.selectedKey().t : Editor.playhead);
            rebuildWidgets();
        } catch (NumberFormatException e) {
            Studio.say(Component.literal("Type 3 or 5 numbers: x y z, or x y z yaw pitch."));
        }
    }

    private void save() {
        try {
            if (Editor.shot.name == null || Editor.shot.name.equals("shot")) Editor.shot.name = "shot-" + System.currentTimeMillis() / 1000;
            Editor.shot.save();
            Studio.say(Component.literal("Saved as director/shots/" + Editor.shot.name + ".json"));
        } catch (Exception e) { Studio.say(Component.literal("Save failed: " + e.getMessage())); }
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
    }

    /** Rebuilds the key controls when the selection changed (keeps a half-typed coordinate). */
    private void changed() {
        if (Editor.selected != lastSelected && (coords == null || !coords.isFocused())) rebuildWidgets();
    }

    @Override
    public void tick() { changed(); }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        // keep the world sharp: only the slim bar at the bottom is darkened
        Flat.fill(g, 0, barTop, width, height, 0xB80C0C10);
        Flat.fill(g, 0, barTop, width, barTop + 1, 0x30FFFFFF);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        Flat.text(g, "Timeline", MARGIN, barTop + 4, Flat.ACCENT);
        Shot.Key k = Editor.selectedKey();
        String mid = k != null ? String.format(Locale.ROOT, "Key %d · %.1f s", Editor.selected + 1, k.t) : "Click the track to preview · click a key to edit it";
        Flat.text(g, mid, MARGIN + Flat.width("Timeline") + 10, barTop + 4, Flat.TEXT_DIM);
        String right = String.format(Locale.ROOT, "%s   %.1f s", Editor.summary(), Editor.playhead);
        Flat.text(g, right, width - MARGIN - Flat.width(right), barTop + 4, Flat.TEXT_DIM);
    }

    @Override
    public void onClose() {
        Editor.stopPreview();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
