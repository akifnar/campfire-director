package dev.campfire.director;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * A simple timeline in the spirit of Replay Mod: one slim strip at the bottom with a few icon buttons and a
 * time ruler. Selecting a key opens a small card above its marker with zoom, tilt, speed and coordinates.
 * Shot-wide settings (look at, shake, saving) live in the panel's Shot tab.
 */
public class TimelineScreen extends Screen {
    static final int STRIP_H = 34, BTN = 18, M = 6;
    private int lastSelected = Integer.MIN_VALUE;
    private int stripTop;
    private TimelineWidget track;
    private EditBox coords;
    private int cardX, cardY, cardW, cardH;

    public TimelineScreen() {
        super(Component.literal("Timeline"));
    }

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        stripTop = height - STRIP_H;
        int by = stripTop + (STRIP_H - BTN) / 2 + 3, x = M;
        Flat.Button play = addRenderableWidget(new Flat.Button(x, by, BTN, BTN, () -> "",
                b -> { if (Studio.shotActive) Studio.stop(); else play(false); }, false)
                .icon(() -> Studio.shotActive && !Studio.recordingShot ? Flat.Icon.STOP : Flat.Icon.PLAY));
        play.setTooltip(Tooltip.create(Component.literal("Play the shot (" + Studio.keyName(Studio.playKey) + ")")));
        x += BTN + 2;
        Flat.Button rec = addRenderableWidget(new Flat.Button(x, by, BTN, BTN, () -> "",
                b -> { if (Studio.recordingShot) Studio.stop(); else play(true); }, false)
                .icon(() -> Studio.recordingShot ? Flat.Icon.STOP : Flat.Icon.RECORD));
        rec.setTooltip(Tooltip.create(Component.literal("Record the shot to MP4 (" + Studio.keyName(Studio.recordKey) + ")")));
        x += BTN + 6;
        Flat.Button add = addRenderableWidget(new Flat.Button(x, by, BTN, BTN, () -> "+", b -> {
            Editor.stopPreview();
            Studio.say(Component.literal(String.format(Locale.ROOT, "Fly to the spot and press %s to set a key at %.1f s.", Studio.keyName(Studio.keyKey), Editor.playhead)));
            onClose();
        }, false));
        add.setTooltip(Tooltip.create(Component.literal("Add a key here: closes the timeline, fly to the spot, then press " + Studio.keyName(Studio.keyKey))));
        x += BTN + 2;
        Flat.Button del = addRenderableWidget(new Flat.Button(x, by, BTN, BTN, () -> "✕", b -> { Editor.removeSelected(); rebuildWidgets(); }, false).danger());
        del.setTooltip(Tooltip.create(Component.literal("Delete the selected key")));
        del.active = Editor.selectedKey() != null;
        x += BTN + 8;
        track = addRenderableWidget(new TimelineWidget(x, stripTop + 14, width - x - M, STRIP_H - 18, this::changed));

        // the selected key's card, floating above its marker
        Shot.Key k = Editor.selectedKey();
        coords = null;
        if (k != null) {
            cardW = Math.min(300, width - 2 * M);
            cardH = 2 * BTN + 3 * 4 + 10;
            cardX = Math.max(M, Math.min(width - M - cardW, track.toX(k.t) - cardW / 2));
            cardY = stripTop - cardH - 6;
            int x0 = cardX + 6, y0 = cardY + 14, w3 = (cardW - 12 - 2 * 3) / 3;
            addRenderableWidget(new Flat.Slider(x0, y0, w3, BTN, 0, 130, 1, () -> k.fov, v -> { k.fov = v < 10 ? 0 : v; Editor.previewAt(k.t); },
                    v -> v < 10 ? "Zoom: normal" : String.format(Locale.ROOT, "Zoom %.0f°", v)));
            addRenderableWidget(new Flat.Slider(x0 + w3 + 3, y0, w3, BTN, -60, 60, 1, () -> k.roll, v -> { k.roll = Math.abs(v) < 2 ? 0 : v; Editor.previewAt(k.t); },
                    v -> String.format(Locale.ROOT, "Tilt %.0f°", v)));
            addRenderableWidget(new Flat.Button(x0 + 2 * (w3 + 3), y0, cardW - 12 - 2 * (w3 + 3), BTN, () -> Editor.easeLabel(k.ease), b -> Editor.cycleEase(), false));
            int y1 = y0 + BTN + 4, applyW = 50;
            coords = new EditBox(font, x0 + 1, y1 + 1, cardW - 12 - applyW - 5, BTN - 2, Component.literal("Coordinates"));
            coords.setMaxLength(120);
            coords.setHint(Component.literal("x y z [yaw pitch]"));
            coords.setValue(String.format(Locale.ROOT, "%.1f %.1f %.1f %.1f %.1f", k.x, k.y, k.z, k.yaw, k.pitch));
            addRenderableWidget(coords);
            addRenderableWidget(new Flat.Button(cardX + cardW - 6 - applyW, y1, applyW, BTN, () -> "Apply", b -> applyCoords(), false));
        }
        lastSelected = Editor.selected;
    }

    /** "x y z [yaw pitch]" for the selected key. */
    private void applyCoords() {
        Shot.Key k = Editor.selectedKey();
        if (coords == null || k == null) return;
        String[] p = coords.getValue().trim().split("[\\s,]+");
        try {
            if (p.length != 3 && p.length != 5) throw new NumberFormatException();
            k.x = Double.parseDouble(p[0]); k.y = Double.parseDouble(p[1]); k.z = Double.parseDouble(p[2]);
            if (p.length == 5) { k.yaw = Double.parseDouble(p[3]); k.pitch = Double.parseDouble(p[4]); }
            Editor.shot.normalize();
            Editor.previewAt(k.t);
        } catch (NumberFormatException e) {
            Studio.say(Component.literal("Type 3 or 5 numbers: x y z, or x y z yaw pitch."));
        }
    }

    private void play(boolean record) {
        String err = Editor.play(record, true);
        if (err != null) Studio.say(Component.literal(err));
    }

    /** Rebuilds when the selection changed (keeps a half-typed coordinate). */
    private void changed() {
        if (Editor.selected != lastSelected && (coords == null || !coords.isFocused())) rebuildWidgets();
    }

    @Override
    public void tick() { changed(); }

    private static final java.lang.invoke.MethodHandle SUPER_RENDER_OLD = LegacyUi.superRender(java.lang.invoke.MethodHandles.lookup(), TimelineScreen.class);

    /** 26.2–26.3 signatures (see LegacyUi). */
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float pt) { extractBackground(g); }

    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        LegacyUi.call(SUPER_RENDER_OLD, this, g, mx, my, pt);
        extractOverlay(g);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        // only the strip (and the key card) are darkened; the world stays sharp
        Flat.fill(g, 0, stripTop, width, height, 0xC80C0C10);
        Flat.fill(g, 0, stripTop, width, stripTop + 1, 0x30FFFFFF);
        if (Editor.selectedKey() != null) {
            Flat.fill(g, cardX, cardY, cardX + cardW, cardY + cardH, 0xD8101014);
            Flat.fill(g, cardX, cardY, cardX + cardW, cardY + 1, Flat.ACCENT);
            int mxk = track.toX(Editor.selectedKey().t);
            Flat.fill(g, mxk - 1, cardY + cardH, mxk + 1, stripTop + 14, 0x80FFB347); // stem down to the marker
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        extractOverlay(g);
    }

    /** Labels and text drawn on top of the widgets. */
    private void extractOverlay(GuiGraphicsExtractor g) {
        // ruler labels above the track, on the same seconds as the tall ticks
        double span = track.span(), dur = Editor.shot.duration(), head = track.head();
        int step = track.labelStep();
        String right = Editor.shot.keys.size() >= 2 ? String.format(Locale.ROOT, "%.1f / %.1f s", head, dur) : String.format(Locale.ROOT, "%.1f s", head);
        String keys = Editor.shot.keys.size() == 1 ? "1 key" : Editor.shot.keys.size() + " keys";
        int rightEdge = width - M - Flat.width(right) - Flat.width(keys) - 16; // leave room for the readout
        for (int s = 0; s <= (int) span; s += step) if (track.toX(s) < rightEdge) Flat.text(g, s + "s", track.toX(s) - (s == 0 ? 0 : Flat.width(s + "s") / 2), stripTop + 4, Flat.TEXT_DIM);
        // past the end of the shot the readout turns orange: a key set there extends the shot
        Flat.text(g, right, width - M - Flat.width(right), stripTop + 4, Editor.shot.keys.size() >= 2 && head > dur + 0.05 ? Flat.ACCENT : Flat.TEXT);
        Flat.text(g, keys, width - M - Flat.width(right) - 10 - Flat.width(keys), stripTop + 4, Flat.TEXT_DIM);
        Shot.Key k = Editor.selectedKey();
        if (k != null) Flat.text(g, String.format(Locale.ROOT, "Key %d · %.1f s", Editor.selected + 1, k.t), cardX + 6, cardY + 4, Flat.ACCENT);
        else if (Editor.shot.keys.isEmpty()) {
            String hint = "No keys yet: press " + Studio.keyName(Studio.keyKey) + " in the world to add one, or use a template in the panel (" + Studio.keyName(Studio.panelKey) + ").";
            var lines = font.split(Component.literal(hint), width - 2 * M - 16);
            int hy = stripTop - 6 - lines.size() * 10;
            for (var line : lines) { g.text(font, line, (width - font.width(line)) / 2, hy, Flat.TEXT, true); hy += 10; }
        }
    }

    @Override
    public void removed() {
        Editor.stopPreview(); // also when another screen replaces the timeline
        super.removed();
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
