package dev.campfire.director;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/**
 * The time track: a bar with one tick per second, a marker per key and the playhead.
 * Click to move the playhead (the camera jumps there), click a marker to select it, drag it to retime.
 */
public class TimelineWidget extends AbstractWidget {
    static final int BG = 0xC0101018, TICK = 0x60FFFFFF, KEY = 0xFFFFFFFF, SELECTED = 0xFFFFB347, HEAD = 0xFFFF5A36, PLAYING = 0xFF3FE6FF;
    private final Runnable onChange;
    private boolean draggingKey = false;

    public TimelineWidget(int x, int y, int w, int h, Runnable onChange) {
        super(x, y, w, h, Component.literal("Timeline"));
        this.onChange = onChange;
    }

    /** Visible span: the shot plus a little room after it for new keys. */
    private double dragSpan = -1;

    double span() { return dragSpan > 0 ? dragSpan : Math.max(5, Editor.shot.duration() + Editor.SPACING); }

    int toX(double t) { return getX() + 4 + (int) Math.round((getWidth() - 8) * t / span()); }

    double toTime(double x) { return Math.max(0, (x - getX() - 4) / (getWidth() - 8) * span()); }

    /** Seconds between labelled (tall) ticks, so labels stay at least ~26 px apart. */
    int labelStep() {
        int step = 1;
        for (int st : new int[]{1, 2, 5, 10, 15, 30, 60}) { step = st; if (toX(st) - toX(0) >= 26) break; }
        return step;
    }

    /** Where the playhead is drawn: the running shot's time while playing, else the editing playhead. */
    double head() {
        return Director.mode == Director.Mode.SHOT && !Director.scrubbing() && Studio.shotActive
                ? Math.min(Director.elapsed(), Editor.shot.duration()) : Editor.playhead;
    }

    /** 26.2–26.3 signature (see LegacyUi). */
    protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) { extractWidgetRenderState(g); }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
        int x0 = getX(), y0 = getY(), x1 = x0 + getWidth(), y1 = y0 + getHeight(), cy = y0 + getHeight() / 2;
        g.fill(x0, y0, x1, y1, BG);
        double span = span(), dur = Editor.shot.duration();
        boolean hasShot = Editor.shot.keys.size() >= 2;
        // after the end of the shot: darker, with an end line (room for new keys)
        if (hasShot) {
            int xe = toX(dur);
            g.fill(xe + 1, y0, x1, y1, 0x60000000);
            g.fill(xe, y0, xe + 1, y1, 0x90FFFFFF);
        }
        int step = labelStep();
        for (int s = 0; s <= (int) span; s++) {
            int x = toX(s);
            g.fill(x, y1 - (s % step == 0 ? 7 : 3), x + 1, y1, TICK);
        }
        // the part of the track the shot covers
        if (hasShot) g.fill(toX(0), cy - 1, toX(dur) + 1, cy + 1, 0x803FE6FF);
        // keys as diamonds, the selected one orange with a white outline
        for (int i = 0; i < Editor.shot.keys.size(); i++) {
            int x = toX(Editor.shot.keys.get(i).t);
            boolean sel = i == Editor.selected;
            Flat.diamond(g, x, cy, 5, sel ? 0xFFFFFFFF : 0xFF101014);
            Flat.diamond(g, x, cy, 4, sel ? SELECTED : KEY);
        }
        // playhead: 2 px line with a small triangle cap above the track
        int hx = toX(Math.min(head(), span));
        int hc = Studio.shotActive ? PLAYING : HEAD;
        g.fill(hx, y0 - 1, hx + 2, y1 + 2, hc);
        for (int r = 0; r < 4; r++) g.fill(hx - 3 + r, y0 - 5 + r, hx + 5 - r, y0 - 4 + r, hc);
    }

    /** Index of the key marker under x, or -1. */
    int keyAt(double mx) {
        for (int i = 0; i < Editor.shot.keys.size(); i++) if (Math.abs(toX(Editor.shot.keys.get(i).t) - mx) <= 5) return i;
        return -1;
    }

    @Override
    public void onClick(net.minecraft.client.input.MouseButtonEvent e, boolean doubleClick) {
        double mx = e.x();
        int k = keyAt(mx);
        if (k >= 0) {
            Editor.selected = k;
            draggingKey = true;
            dragSpan = span(); // keep the scale fixed while dragging, or the last key runs away
            Editor.previewAt(Editor.shot.keys.get(k).t);
        } else {
            draggingKey = false;
            Editor.previewAt(toTime(mx));
        }
        onChange.run();
    }

    @Override
    protected void onDrag(net.minecraft.client.input.MouseButtonEvent e, double dx, double dy) {
        double mx = e.x();
        if (draggingKey && Editor.selected > 0) {
            Editor.moveSelected(toTime(mx));
            Editor.previewAt(Editor.shot.keys.get(Editor.selected).t);
        } else if (!draggingKey) {
            Editor.previewAt(toTime(mx));
        }
        onChange.run();
    }

    @Override
    public void onRelease(net.minecraft.client.input.MouseButtonEvent e) {
        draggingKey = false;
        dragSpan = -1;
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) { }
}
