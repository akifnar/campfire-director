package dev.campfire.director;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Everything that makes the mod usable without reading docs: the in-game panel (J), path preview,
 * no pausing while a shot runs, setup hints in chat, and the discovery file the MCP server reads.
 * Version-specific UI code lives here and in StudioScreen so ports only touch these two files.
 */
public final class Studio {
    public static final String SETUP_COMMAND =
            "pipx install \"git+https://github.com/akifnar/campfire-director#subdirectory=mcp\" && claude mcp add minecraft -- campfire-director-mcp";

    static KeyMapping panelKey, keyKey, playKey, recordKey, timelineKey;
    /** Shot length used by the panel slider and templates. */
    static double length = 10;
    /** Selected template in the panel. */
    static int template = 0;
    static boolean preview = true;
    /** Keep drawing the path while a shot plays (shows up in the recording). Off by default. */
    static boolean previewInVideo = false;
    /** Set by the "awake" command (the MCP benchmark uses it). */
    static volatile boolean keepAwake = false;
    /** The panel started a recording that should stop when the camera move ends. */
    static boolean recordingShot = false;
    /** A panel/'shot' camera move is running; the camera returns to the player when it ends. */
    static boolean shotActive = false;
    static Boolean savedPauseOnLostFocus = null;
    static boolean welcomedThisSession = false;
    static int tick = 0;

    /** All key mappings, registered by the loader entry point (Fabric directly, NeoForge/Forge in their key event). */
    public static final java.util.List<KeyMapping> KEYS = new java.util.ArrayList<>();

    public static KeyMapping.Category category;

    /** Creates the key mappings once (safe to call early, e.g. from a loader's key registration event). */
    public static synchronized void createKeys() {
        if (panelKey != null) return;
        if (category == null) category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("campfire_director", "main"));
        panelKey = bind("panel", InputConstants.KEY_J);
        keyKey = bind("key", InputConstants.KEY_K);
        playKey = bind("play", InputConstants.KEY_H);
        recordKey = bind("record", InputConstants.KEY_Y);
        timelineKey = bind("timeline", InputConstants.KEY_U);
    }

    static void init() {
        createKeys();
    }

    /** The short KeyMapping constructor exists in every 26.x release (the InputConstants.Type names do not). */
    static KeyMapping bind(String name, int key) {
        KeyMapping k = new KeyMapping("key.campfire_director." + name, key, category);
        KEYS.add(k);
        return k;
    }

    /** The panel or the timeline is open (toasts like the WASD tutorial are hidden then, they cover the panel). */
    public static boolean directorScreenOpen() {
        var s = Minecraft.getInstance().gui.screen();
        return s instanceof StudioScreen || s instanceof TimelineScreen;
    }

    static String keyName(KeyMapping k) { return k == null ? "?" : k.getTranslatedKeyMessage().getString(); }

    static void overlay(Minecraft mc, String text) { mc.gui.hud.setOverlayMessage(Component.literal(text), false); }

    /** Called at the end of every client tick. */
    static void tick(Minecraft mc) {
        tick++;
        Shot.defaultFov = mc.options.fov().get();
        while (panelKey.consumeClick()) if (mc.gui.screen() == null) openPanel(mc);
        while (playKey.consumeClick()) if (mc.gui.screen() == null && mc.player != null) {
            if (shotActive) { stop(); overlay(mc, "Stopped"); }
            else { String err = Editor.play(false, false); overlay(mc, err != null ? err : "Playing " + Editor.summary()); }
        }
        while (recordKey.consumeClick()) if (mc.gui.screen() == null && mc.player != null) {
            if (recordingShot) { stop(); overlay(mc, "Recording stopped"); }
            else if (Recorder.on) { Recorder.stop(); overlay(mc, "Recording stopped"); }
            else { String err = Editor.play(true, false); overlay(mc, err != null ? err : "Recording " + Editor.summary()); }
        }
        while (timelineKey.consumeClick()) if (mc.gui.screen() == null) openTimeline(mc);
        while (keyKey.consumeClick()) if (mc.gui.screen() == null && mc.player != null && !Director.overrideActive()) {
            // set a key at the timeline playhead (or after the last key), then move the playhead on
            double at = Editor.shot.keys.isEmpty() ? 0 : Editor.playhead;
            Editor.setKeyAt(at, camera(mc));
            Editor.playhead = Editor.shot.duration() + Editor.SPACING;
            mc.gui.hud.setOverlayMessage(Component.literal(String.format(Locale.ROOT, "Key %d set at %.1f s (%s)", Editor.selected + 1, at, Editor.summary())), false);
        }
        keepRunningWhileBusy(mc);
        if (shotActive && (Director.finished() || Director.mode == Director.Mode.NONE)) {
            shotActive = false;
            Director.mode = Director.Mode.NONE;
            if (recordingShot) {
                recordingShot = false;
                String r = Recorder.stop();
                if (r.startsWith("OK")) say(Component.literal("Recording saved. ").append(openFolder("Open folder", Config.workDir().resolve("recordings"))));
            }
        }
        if (mc.player != null && !welcomedThisSession) {
            welcomedThisSession = true;
            if (Config.get().welcomeVersion < 2) {
                Config.get().welcomed = true;
                Config.get().welcomeVersion = 2;
                Config.save();
                welcome();
            }
        }
    }

    // ---- 1. no pausing while a shot, recording, performance or benchmark is running

    static boolean busy() {
        return Director.overrideActive() || Recorder.on || Performance.running || keepAwake;
    }

    static boolean wasFilming = false;

    static void keepRunningWhileBusy(Minecraft mc) {
        Config cfg = Config.get();
        // Settings > Run in background: remember the player's own choice in the config, so it survives restarts
        if (cfg.keepRunning) {
            if (cfg.ownPauseOnLostFocus == null) { cfg.ownPauseOnLostFocus = savedPauseOnLostFocus != null ? savedPauseOnLostFocus : mc.options.pauseOnLostFocus; Config.save(); }
            mc.options.pauseOnLostFocus = false;
        } else if (cfg.ownPauseOnLostFocus != null && savedPauseOnLostFocus == null) {
            mc.options.pauseOnLostFocus = cfg.ownPauseOnLostFocus;
            cfg.ownPauseOnLostFocus = null;
            Config.save();
        }
        if (busy()) {
            if (savedPauseOnLostFocus == null) {
                savedPauseOnLostFocus = cfg.ownPauseOnLostFocus != null ? cfg.ownPauseOnLostFocus : mc.options.pauseOnLostFocus;
                mc.options.pauseOnLostFocus = false;
            }
        } else if (savedPauseOnLostFocus != null) {
            mc.options.pauseOnLostFocus = cfg.keepRunning ? false : savedPauseOnLostFocus;
            savedPauseOnLostFocus = null;
        }
        // a pause menu that is open when filming starts (or that the OS opened in the background) would freeze
        // the shot; a menu opened on purpose with Esc during a focused shot is left alone
        boolean filming = Director.overrideActive() && !Director.scrubbing() || Recorder.on || Performance.running || keepAwake;
        if (filming && mc.gui.screen() instanceof net.minecraft.client.gui.screens.PauseScreen && (!wasFilming || !mc.isWindowActive())) mc.gui.setScreen(null);
        wasFilming = filming;
    }

    // ---- 2. discovery file, so the MCP server finds the running game without MC_GAME_DIR

    static Path discoveryFile() {
        return Path.of(System.getProperty("user.home"), ".campfire-director", "active.json");
    }

    static void writeDiscoveryFile() {
        Config cfg = Config.get();
        JsonObject o = new JsonObject();
        o.addProperty("port", cfg.port);
        o.addProperty("token", cfg.token);
        o.addProperty("gameDir", Config.workDir().getParent().toAbsolutePath().toString());
        o.addProperty("minecraft", SharedConstants.getCurrentVersion().name());
        o.addProperty("pid", ProcessHandle.current().pid());
        Path f = discoveryFile();
        try {
            Files.createDirectories(f.getParent());
            Files.writeString(f, o.toString());
            try { Files.setPosixFilePermissions(f, PosixFilePermissions.fromString("rw-------")); } catch (UnsupportedOperationException ignored) { }
        } catch (Exception e) {
            System.err.println("[campfire-director] cannot write " + f + ": " + e);
            return;
        }
        long pid = ProcessHandle.current().pid();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try { if (Files.readString(f).contains("\"pid\":" + pid)) Files.delete(f); } catch (Exception ignored) { }
        }));
    }

    // ---- 3. hints in chat

    static void say(Component c) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.gui.hud.getChat().addClientSystemMessage(Component.literal("[Director] ").withStyle(ChatFormatting.GOLD).append(c));
    }

    static MutableComponent copyButton(String label, String text) {
        return Component.literal("[" + label + "]").withStyle(s -> s.withColor(ChatFormatting.AQUA).withUnderlined(true)
                .withClickEvent(new ClickEvent.CopyToClipboard(text))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(text))));
    }

    static MutableComponent openFolder(String label, Path dir) {
        return Component.literal("[" + label + "]").withStyle(s -> s.withColor(ChatFormatting.AQUA).withUnderlined(true)
                .withClickEvent(new ClickEvent.OpenFile(dir.toAbsolutePath())));
    }

    /** A short quick-start guide in chat, shown once per major version. */
    static void welcome() {
        say(Component.literal("Campfire Director 2.0 is ready. Quick start:").withStyle(ChatFormatting.WHITE));
        line("1.", Component.literal("Press ").append(key(panelKey)).append(" for the camera panel."));
        line("2.", Component.literal("Fly around and press ").append(key(keyKey)).append(" to drop camera keys, or pick a template in the panel."));
        line("3.", Component.literal("Press ").append(key(playKey)).append(" to play the shot, ").append(key(recordKey)).append(" to record it as an MP4."));
        line("4.", Component.literal("Fine-tune zoom, tilt and timing in the timeline (").append(key(timelineKey)).append(")."));
        line("AI:", Component.literal("let an assistant direct: ").append(copyButton("Copy setup command", SETUP_COMMAND)));
    }

    private static void line(String n, Component c) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.gui.hud.getChat().addClientSystemMessage(Component.literal("  " + n + " ").withStyle(ChatFormatting.GOLD).append(c.copy().withStyle(ChatFormatting.GRAY)));
    }

    private static MutableComponent key(KeyMapping k) {
        return Component.literal(keyName(k)).withStyle(ChatFormatting.YELLOW);
    }

    static String ffmpegHint() {
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        return os.contains("mac") ? "brew install ffmpeg" : os.contains("win") ? "winget install ffmpeg" : "sudo apt install ffmpeg";
    }

    static void ffmpegMissing() {
        say(Component.literal("Recording needs ffmpeg. Install it with ").append(copyButton(ffmpegHint(), ffmpegHint()))
                .append(" and try again."));
    }

    // ---- 4. version-specific helpers for the editor (Editor and Shot are version independent)

    /** The current camera as x, y, z, yaw, pitch. */
    static double[] camera(Minecraft mc) {
        Camera cam = mc.gameRenderer.mainCamera();
        var p = cam.position();
        return new double[]{p.x, p.y, p.z, cam.yRot(), cam.xRot()};
    }

    /** What a template should frame: the block you look at (up to 128 blocks away), else yourself. */
    static double[] subject(Minecraft mc) {
        var pl = mc.player;
        if (pl == null) return null;
        var hit = pl.pick(128, 1f, true); // stop at water surfaces, not the sea floor
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
            var v = hit.getLocation();
            return new double[]{v.x, v.y + 1, v.z};
        }
        return new double[]{pl.getX(), pl.getY() + 1.2, pl.getZ()};
    }

    /** Ground height (top solid block, ignoring leaves) at x, z. */
    static double ground(Minecraft mc, double x, double z) {
        return mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
    }

    /**
     * Keeps a template's camera out of the terrain: every key, and the path between keys, stays at
     * least 2 blocks above the ground. Keys are raised; the look-at target keeps them aimed.
     */
    static void keepAboveGround(Minecraft mc, Shot shot) {
        if (mc.level == null || shot.keys.isEmpty()) return;
        boolean smooth = shot.smoothEnds;
        shot.smoothEnds = false;
        for (int pass = 0; pass < 3; pass++) {
            double d = shot.duration();
            int steps = Math.max(8, (int) (d * 10));
            for (int i = 0; i <= steps; i++) {
                double t = d * i / steps;
                double[] p = shot.pose(t);
                double need = ground(mc, p[0], p[2]) + 2 - p[1];
                if (need <= 0) continue;
                // raise the keys around this point
                for (Shot.Key k : shot.keys) {
                    double w = d <= 0 ? 1 : Math.max(0, 1 - Math.abs(k.t - t) / Math.max(0.5, d / Math.max(1, shot.keys.size() - 1)));
                    if (w > 0) k.y += need * w + 0.2;
                }
            }
        }
        for (Shot.Key k : shot.keys) k.y = Math.max(k.y, ground(mc, k.x, k.z) + 2);
        shot.smoothEnds = smooth;
    }

    /** Starts a recording for a shot. Returns an error message, or null when recording started. */
    static String startRecording(String name) {
        try {
            String r = Recorder.start(name, 60);
            if (!r.startsWith("OK")) {
                if (r.contains("ffmpeg")) ffmpegMissing();
                return r.replaceFirst("^ERR ", "");
            }
            recordingShot = true;
            return null;
        } catch (Exception e) {
            return "Recording failed: " + e.getMessage();
        }
    }

    /** Called right before a shot starts playing. */
    static void beforeShot() {
    }

    static void stop() {
        Director.mode = Director.Mode.NONE;
        Director.scrubTime = -1;
        shotActive = false;
        if (recordingShot) { recordingShot = false; Recorder.stop(); }
    }

    static void openPanel(Minecraft mc) { mc.gui.setScreen(new StudioScreen()); }

    static void openTimeline(Minecraft mc) { mc.gui.setScreen(new TimelineScreen()); }

    /** Whether the path line should be drawn this frame (never during playback unless filming it on purpose). */
    static boolean pathVisibleNow() {
        if (!preview) return false;
        if (Recorder.on) return previewInVideo; // never in a recording unless asked for
        return Director.mode == Director.Mode.NONE || Director.scrubbing();
    }

    /** Points along the shot, evenly spaced in time (ignoring ease-in/out), for drawing the path. */
    static double[][] samplePath(Shot s) {
        double d = s.duration();
        int steps = Math.max(24, (int) (d * 16));
        boolean smooth = s.smoothEnds;
        s.smoothEnds = false;
        double[][] out = new double[steps + 1][];
        for (int i = 0; i <= steps; i++) out[i] = s.pose(d * i / steps);
        s.smoothEnds = smooth;
        return out;
    }

    static void openFolder(Path dir) {
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        String[] cmd = os.contains("mac") ? new String[]{"open", dir.toString()}
                : os.contains("win") ? new String[]{"explorer", dir.toString()} : new String[]{"xdg-open", dir.toString()};
        try { new ProcessBuilder(cmd).start(); } catch (Exception e) { say(Component.literal("Recordings are in " + dir)); }
    }

    private Studio() { }
}
