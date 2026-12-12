package dev.campfire.director;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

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

    static KeyMapping panelKey;
    /** Keyframes captured in the panel: x, y, z, yaw, pitch. */
    static final List<double[]> points = new ArrayList<>();
    static double seconds = 10;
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

    static void init() {
        try {
            // the short constructor exists in every 26.x release (the InputConstants.Type names do not)
            KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("campfire_director", "main"));
            panelKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.campfire_director.panel", InputConstants.KEY_J, category));
        } catch (Throwable t) {
            System.err.println("[campfire-director] could not register the J key, use the 'panel' command instead: " + t);
        }
        writeDiscoveryFile();
    }

    /** Called at the end of every client tick. */
    static void tick(Minecraft mc) {
        tick++;
        while (panelKey != null && panelKey.consumeClick()) if (mc.gui.screen() == null) mc.gui.setScreen(new StudioScreen());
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
            if (!Config.get().welcomed) {
                Config.get().welcomed = true;
                Config.save();
                welcome();
            }
        }
        boolean showNow = Director.mode == Director.Mode.NONE || (previewInVideo && shotActive);
        if (preview && points.size() > 0 && showNow && mc.level != null && tick % 4 == 0) drawPreview(mc);
    }

    // ---- 1. no pausing while a shot, recording, performance or benchmark is running

    static boolean busy() {
        return Director.overrideActive() || Recorder.on || Performance.running || keepAwake;
    }

    static void keepRunningWhileBusy(Minecraft mc) {
        if (busy()) {
            if (savedPauseOnLostFocus == null) {
                savedPauseOnLostFocus = mc.options.pauseOnLostFocus;
                mc.options.pauseOnLostFocus = false;
            }
            // a pause menu opened before the shot started would freeze the recording
            if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.PauseScreen) mc.gui.setScreen(null);
        } else if (savedPauseOnLostFocus != null) {
            mc.options.pauseOnLostFocus = savedPauseOnLostFocus;
            savedPauseOnLostFocus = null;
        }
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

    static void welcome() {
        say(Component.literal("Ready. Press ").append(Component.literal("J").withStyle(ChatFormatting.YELLOW))
                .append(" to open the camera panel. Want an AI assistant to direct? ")
                .append(copyButton("Copy setup command", SETUP_COMMAND)));
    }

    static String ffmpegHint() {
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        return os.contains("mac") ? "brew install ffmpeg" : os.contains("win") ? "winget install ffmpeg" : "sudo apt install ffmpeg";
    }

    static void ffmpegMissing() {
        say(Component.literal("Recording needs ffmpeg. Install it with ").append(copyButton(ffmpegHint(), ffmpegHint()))
                .append(" and try again."));
    }

    // ---- 4. panel actions

    static void addPoint(Minecraft mc) {
        Camera cam = mc.gameRenderer.mainCamera();
        var p = cam.position();
        points.add(new double[]{p.x, p.y, p.z, cam.yRot(), cam.xRot()});
    }

    static boolean play(boolean record) {
        if (points.size() < 2) return false;
        List<double[]> k = new ArrayList<>();
        for (double[] p : points) k.add(p.clone());
        Director.unwrapYaw(k);
        Director.keys = k;
        Director.lookAt = null;
        Director.seconds = seconds;
        Director.ease = true;
        Director.loop = false;
        if (record) {
            try {
                String r = Recorder.start("shot-" + System.currentTimeMillis(), 60);
                if (!r.startsWith("OK")) {
                    if (r.contains("ffmpeg")) ffmpegMissing(); else say(Component.literal(r));
                    return false;
                }
                recordingShot = true;
            } catch (Exception e) {
                say(Component.literal("Recording failed: " + e.getMessage()));
                return false;
            }
        }
        if (!previewInVideo) Minecraft.getInstance().particleEngine.clearParticles();
        Director.startNanos = System.nanoTime();
        Director.mode = Director.Mode.PATH;
        shotActive = true;
        return true;
    }

    static void orbitMe(Minecraft mc, boolean record) {
        if (mc.player == null) return;
        var p = mc.player.position();
        Director.orbit = new double[]{p.x, p.y + 1, p.z, 12, 6, mc.player.getYRot() + 90, mc.player.getYRot() + 450};
        Director.seconds = seconds;
        Director.ease = true;
        Director.loop = false;
        if (record) {
            try {
                String r = Recorder.start("orbit-" + System.currentTimeMillis(), 60);
                if (!r.startsWith("OK")) { if (r.contains("ffmpeg")) ffmpegMissing(); else say(Component.literal(r)); return; }
                recordingShot = true;
            } catch (Exception e) { say(Component.literal("Recording failed: " + e.getMessage())); return; }
        }
        if (!previewInVideo) mc.particleEngine.clearParticles();
        Director.startNanos = System.nanoTime();
        Director.mode = Director.Mode.ORBIT;
        shotActive = true;
    }

    static void stop() {
        Director.mode = Director.Mode.NONE;
        shotActive = false;
        if (recordingShot) { recordingShot = false; Recorder.stop(); }
    }

    /** Cyan dust along the spline and a big white dot on each keyframe; drawn at any distance. */
    static void drawPreview(Minecraft mc) {
        for (double[] p : points) mc.level.addAlwaysVisibleParticle(new net.minecraft.core.particles.DustParticleOptions(0xFFFFFF, 4.0f), p[0], p[1], p[2], 0, 0, 0);
        if (points.size() < 2) return;
        int n = points.size(), steps = 30 * (n - 1);
        for (int s = 0; s <= steps; s++) {
            double t = (double) s / steps * (n - 1);
            int i = Math.min((int) Math.floor(t), n - 2);
            double u = t - i;
            double[] p0 = points.get(Math.max(i - 1, 0)), p1 = points.get(i), p2 = points.get(i + 1), p3 = points.get(Math.min(i + 2, n - 1));
            mc.level.addAlwaysVisibleParticle(new net.minecraft.core.particles.DustParticleOptions(0x3FE6FF, 3.0f),
                    Director.catmull(p0[0], p1[0], p2[0], p3[0], u),
                    Director.catmull(p0[1], p1[1], p2[1], p3[1], u),
                    Director.catmull(p0[2], p1[2], p2[2], p3[2], u), 0, 0, 0);
        }
    }

    static void openFolder(Path dir) {
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        String[] cmd = os.contains("mac") ? new String[]{"open", dir.toString()}
                : os.contains("win") ? new String[]{"explorer", dir.toString()} : new String[]{"xdg-open", dir.toString()};
        try { new ProcessBuilder(cmd).start(); } catch (Exception e) { say(Component.literal("Recordings are in " + dir)); }
    }

    private Studio() { }
}
