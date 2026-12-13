package dev.campfire.director;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The camera panel (J), laid out like Sodium's options: tabs on the left, labelled rows on the right,
 * a description of the hovered row at the bottom and the main actions in a footer.
 */
public class StudioScreen extends Screen {
    static int tab = 0;
    static final String[] TABS = {"Shot", "Templates", "Recording", "Settings"};
    static double templateScale = 1;
    /** Shown in the help box when nothing is hovered: what this tab is for, in one breath. */
    static final String[] INTROS = {
            "Fly to a spot and press + Add here. Two keys make a shot; Play shows it, Record saves an MP4.",
            "Look at a build (or at the sky to film yourself) and pick a move. Size sets how far the camera stays.",
            "What ends up in the video, and where the files go.",
            "How Director behaves, and the setup for AI assistants."};
    /** The panel holds at most this many rows, so the footer sits at the same height on every tab. */
    static final int MAX_ROWS = 7;
    private boolean clearArmed = false;

    private record Row(String label, String desc, AbstractWidget widget, int y) { }

    private final List<Row> rows = new ArrayList<>();
    private String message = null;
    private int side, sideX, top, contentX, contentW, footerY;

    public StudioScreen() {
        super(Component.literal("Campfire Director"));
    }

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        rows.clear();
        // two floating cards (tabs, content) centred on screen, so the world stays visible around them
        int cardsW = Math.min(width - 24, 470);
        side = Math.min(110, cardsW / 4);
        int left = (width - cardsW) / 2;
        top = Math.max(30, height / 2 - 118);
        sideX = left;
        contentX = left + side + 14;
        contentW = cardsW - side - 14 - 8;

        for (int i = 0; i < TABS.length; i++) {
            final int t = i;
            addRenderableWidget(new Flat.Button(sideX + 6, top + i * 22, side - 12, 20, () -> TABS[t], b -> { tab = t; message = null; clearArmed = false; rebuildWidgets(); }, false)
                    .selectedWhen(() -> tab == t));
        }

        int y = top;
        // controls take about half of the row, so labels never run into them on small windows
        int cw = Math.min(150, contentW / 2), cx = contentX + contentW - cw;
        switch (tab) {
            case 0 -> {
                row("Keys", "Fly somewhere and add a key where the camera should be. Tip: in the world, K sets a key at the timeline playhead.",
                        new Flat.Button(cx, y, cw / 2 - 1, 20, () -> "+ Add here", b -> { Editor.addKeyAtEnd(Studio.camera(mc)); message = null; }, false), y);
                addRenderableWidget(new Flat.Button(cx + cw / 2 + 1, y, cw / 2 - 1, 20, () -> "Undo", b -> Editor.removeLast(), false));
                y += 22;
                row("Length", "Stretches or squeezes the whole shot. Also the length of new templates.",
                        new Flat.Slider(cx, y, cw, 20, 2, 60, 1, () -> Editor.shot.keys.size() >= 2 ? Editor.shot.duration() : Studio.length, v -> { Studio.length = v; Editor.setLength(v); }, v -> String.format(Locale.ROOT, "%.0f s", v)), y);
                y += 22;
                row("Look at", "Keep the camera pointed at something while it moves: the block you are looking at now, or you.",
                        new Flat.Button(cx, y, cw, 20, StudioScreen::lookLabel, b -> cycleLook(mc), false), y);
                y += 22;
                row("Handheld shake", "A gentle wobble, like a camera held by hand.",
                        new Flat.Slider(cx, y, cw, 20, 0, 1, 0.05, () -> Editor.shot.shake, v -> Editor.shot.shake = v, v -> v < 0.01 ? "Off" : String.format(Locale.ROOT, "%.0f%%", v * 100)), y);
                y += 22;
                row("Ease in and out", "Start and stop gently instead of at full speed.",
                        new Flat.Toggle(cx, y, cw, 20, () -> Editor.shot.smoothEnds, () -> Editor.shot.smoothEnds = !Editor.shot.smoothEnds, "On", "Off"), y);
                y += 22;
                row("Saved shots", "Save this shot to director/shots, or load the next saved one.",
                        new Flat.Button(cx, y, cw / 2 - 1, 20, () -> "Save", b -> saveShot(), false), y);
                addRenderableWidget(new Flat.Button(cx + cw / 2 + 1, y, cw / 2 - 1, 20, () -> "Load ▸", b -> loadNext(), false));
                y += 22;
                row("Clear shot", "Removes every key and starts over. Click twice to be sure.",
                        new Flat.Button(cx, y, cw, 20, () -> clearArmed ? "Click again to clear" : "Clear", b -> {
                            if (!clearArmed) { clearArmed = true; return; }
                            clearArmed = false;
                            Editor.clear();
                            message = "Shot cleared.";
                        }, false).danger(), y);
            }
            case 1 -> {
                row("Size", "How far the camera stays from the subject: 1 for a player or a house, 3 for a big build.",
                        new Flat.Slider(cx, y, cw, 20, 0.5, 4, 0.25, () -> templateScale, v -> templateScale = v, v -> String.format(Locale.ROOT, "%.2fx", v)), y);
                y += 22;
                // a compact two-column grid, so the panel fits on small screens
                int gw = (contentW - 4) / 2;
                for (int i = 0; i < Templates.NAMES.size(); i++) {
                    String name = Templates.NAMES.get(i);
                    int gx = contentX + (i % 2) * (gw + 4);
                    row("", Templates.label(name) + ": " + Templates.describe(name) + ". Frames the block you look at, or you when you look at the sky.",
                            new Flat.Button(gx, y, gw, 20, () -> Templates.label(name), b -> useTemplate(mc, name), false), y);
                    if (i % 2 == 1) y += 23;
                }
                if (Templates.NAMES.size() % 2 == 1) y += 23;
                y -= 22;
            }
            case 2 -> {
                row("Path preview", "Draws the camera path in the world as a line, with a small box on every key.",
                        new Flat.Toggle(cx, y, cw, 20, () -> Studio.preview, () -> Studio.preview = !Studio.preview, "Shown", "Hidden"), y);
                y += 22;
                row("Path in video", "Keep the path line visible in recordings. Usually you want this off.",
                        new Flat.Toggle(cx, y, cw, 20, () -> Studio.previewInVideo, () -> Studio.previewInVideo = !Studio.previewInVideo, "Shown", "Hidden"), y);
                y += 22;
                row("HUD", "Hide the hotbar and crosshair for clean footage.",
                        new Flat.Toggle(cx, y, cw, 20, () -> !mc.gui.hud.isHidden(), () -> mc.gui.hud.toggle(), "Shown", "Hidden"), y);
                y += 22;
                row("Recordings", "MP4 files are saved in your instance's director/recordings folder.",
                        new Flat.Button(cx, y, cw, 20, () -> "Open folder", b -> Studio.openFolder(Config.workDir().resolve("recordings")), false), y);
                y += 22;
                row("Camera", "Stops a running shot and gives the camera back to you.",
                        new Flat.Button(cx, y, cw, 20, () -> "Stop", b -> Studio.stop(), false), y);
            }
            default -> {
                row("Run in background", "Keep the game running (no pause menu) when you click into another window. Shots and recordings always keep running.",
                        new Flat.Toggle(cx, y, cw, 20, () -> Config.get().keepRunning, () -> { Config.get().keepRunning = !Config.get().keepRunning; Config.save(); }, "On", "Off"), y);
                y += 22;
                row("AI assistant", "Copies the one-line setup for Claude Code. The README covers Claude Desktop, Gemini CLI and Cursor.",
                        new Flat.Button(cx, y, cw, 20, () -> message != null && message.startsWith("Copied") ? "Copied!" : "Copy setup command", b -> {
                            mc.keyboardHandler.setClipboard(Studio.SETUP_COMMAND);
                            message = "Copied. Paste it in a terminal.";
                        }, false), y);
                y += 22;
                row("Hotkeys", "J panel, K set key, H play/stop, Y record/stop, U timeline. Change them in Controls.",
                        new Flat.Button(cx, y, cw, 20, () -> "Controls…", b -> mc.gui.setScreen(new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(this, mc.options)), false), y);
            }
        }

        // the same footer height on every tab (room for the longest tab plus two lines of help text)
        footerY = Math.min(height - 30, top + MAX_ROWS * 22 + 36);
        addRenderableWidget(new Flat.Button(sideX + 6, footerY, side - 12, 22, () -> "Done", b -> onClose(), false));
        int fw = (contentW - 8) / 3;
        addRenderableWidget(new Flat.Button(contentX, footerY, fw, 22, () -> Studio.shotActive && !Studio.recordingShot ? "Stop" : "Play",
                b -> { if (Studio.shotActive) Studio.stop(); else start(false); }, false)
                .icon(() -> Studio.shotActive && !Studio.recordingShot ? Flat.Icon.STOP : Flat.Icon.PLAY));
        addRenderableWidget(new Flat.Button(contentX + fw + 4, footerY, fw, 22, () -> "Record", b -> start(true), true).icon(() -> Flat.Icon.RECORD));
        addRenderableWidget(new Flat.Button(contentX + 2 * (fw + 4), footerY, fw, 22, () -> "Timeline ▸", b -> Studio.openTimeline(mc), false));
    }

    private int cw() { return Math.min(150, contentW / 2); }

    /** Bottom of the lowest control, so the help text never covers it. */
    private int lastRowBottom() {
        int b = 0;
        for (Row r : rows) b = Math.max(b, r.widget().getY() + r.widget().getHeight());
        return b;
    }

    private void row(String label, String desc, AbstractWidget w, int y) {
        rows.add(new Row(label, desc, w, y));
        addRenderableWidget(w);
    }

    private void saveShot() {
        try {
            if (Editor.shot.name == null || Editor.shot.name.equals("shot")) Editor.shot.name = "shot-" + System.currentTimeMillis() / 1000;
            Editor.shot.save();
            Editor.loadedFile = Editor.shot.name;
            message = "Saved as " + Editor.shot.name + ".";
        } catch (Exception e) { message = "Save failed: " + e.getMessage(); }
    }

    private void loadNext() {
        var names = Shot.list();
        if (names.isEmpty()) { message = "No saved shots yet."; return; }
        int i = names.indexOf(Editor.loadedFile != null ? Editor.loadedFile : Editor.shot.name);
        String next = names.get((i + 1) % names.size());
        try {
            Editor.load(next);
            message = "Loaded " + next + " (" + Editor.summary() + ").";
        } catch (Exception e) { message = "Load failed: " + e.getMessage(); }
    }

    private void useTemplate(Minecraft mc, String name) {
        double[] subject = Studio.subject(mc);
        if (subject == null) return;
        Editor.loadTemplate(name, subject, Studio.camera(mc), Studio.length, templateScale);
        message = "Loaded " + Templates.label(name) + ". Press Play or Record, or fine-tune it in the timeline.";
    }

    private void start(boolean record) {
        String err = Editor.play(record, false);
        if (err == null) onClose(); else message = err;
    }

    static String lookLabel() {
        Shot s = Editor.shot;
        return s.lookAtEntity != null ? (s.lookAtEntity.equals("@self") ? "Me" : s.lookAtEntity) : s.lookAtPoint != null ? "Fixed point" : "Free";
    }

    /** Free → the block you look at → you → free. */
    static void cycleLook(Minecraft mc) {
        Shot s = Editor.shot;
        if (s.lookAtPoint == null && s.lookAtEntity == null) s.lookAtPoint = Studio.subject(mc);
        else if (s.lookAtPoint != null) { s.lookAtPoint = null; s.lookAtEntity = "@self"; }
        else s.lookAtEntity = null;
    }

    private static final java.lang.invoke.MethodHandle SUPER_RENDER_OLD = LegacyUi.superRender(java.lang.invoke.MethodHandles.lookup(), StudioScreen.class);

    /** 26.2–26.3 signatures (see LegacyUi). */
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float pt) { extractBackground(g); }

    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        LegacyUi.call(SUPER_RENDER_OLD, this, g, mx, my, pt);
        extractOverlay(g);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        // no blur: dark panels, the world stays visible in between
        int bottom = footerY + 22 + 6;
        Flat.fill(g, sideX, top - 28, sideX + side, bottom, 0xE0101014);
        Flat.fill(g, sideX, top - 28, sideX + side, top - 27, Flat.ACCENT);
        Flat.fill(g, contentX - 8, top - 28, contentX + contentW + 8, top - 27, Flat.ACCENT);
        Flat.fill(g, contentX - 8, top - 28, contentX + contentW + 8, bottom, 0xD0101014);
        Flat.fill(g, contentX - 8, top - 6, contentX + contentW + 8, top - 5, 0x30FFFFFF);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        extractOverlay(g);
    }

    /** Labels and text drawn on top of the widgets. */
    private void extractOverlay(GuiGraphicsExtractor g) {
        Flat.text(g, "Campfire", sideX + 8, top - 22, Flat.ACCENT);
        Flat.text(g, "Director", sideX + 8, top - 12, Flat.TEXT);
        Flat.text(g, TABS[tab], contentX, top - 18, Flat.TEXT);
        // shot summary in the sidebar, where toasts can't cover it
        Flat.text(g, Flat.fit(Editor.summary(), side - 14), sideX + 8, top + TABS.length * 22 + 6, Flat.TEXT_DIM);
        String hover = message;
        for (Row r : rows) {
            if (!r.label().isEmpty()) Flat.text(g, Flat.fit(r.label(), contentW - cw() - 6), contentX, r.y() + 6, (r.widget().isHovered() || r.widget().isFocused()) ? Flat.ACCENT : Flat.TEXT);
            if (r.widget().isHovered()) hover = r.desc();
        }
        if (hover == null) hover = INTROS[tab];
        if (footerY - 25 > lastRowBottom() + 2) {
            int y = footerY - 25;
            for (var line : font.split(Component.literal(hover), contentW)) {
                g.text(font, line, contentX, y, Flat.TEXT_DIM, false);
                y += 10;
            }
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
