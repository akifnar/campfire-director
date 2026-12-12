package dev.campfire.director;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * config/campfire_director.json. Created on first launch with a random token.
 * Clients must send "auth &lt;token&gt;" as their first line.
 */
public final class Config {
    public boolean enabled = true;
    public int port = 25599;
    public String token = "";
    /** Path to ffmpeg; empty = search PATH and common install locations. */
    public String ffmpeg = "";
    /** Video encoder; empty = h264_videotoolbox on macOS, libx264 elsewhere. */
    public String encoder = "";
    /** Set after the first-run chat hint has been shown (1.x). */
    public boolean welcomed = false;
    /** The last version whose quick-start guide was shown in chat. */
    public int welcomeVersion = 0;
    /** Never show the pause menu when the window loses focus (panel: Settings > Run in background). */
    public boolean keepRunning = false;
    /** The player's own "pause on lost focus" setting while keepRunning overrides it (restored when turned off). */
    public Boolean ownPauseOnLostFocus = null;

    static Config INSTANCE;

    static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("campfire_director.json"); }

    /** Folder for timelines, recordings and screenshots requested over the socket. */
    static Path workDir() {
        Path p = FabricLoader.getInstance().getGameDir().resolve("director");
        try { Files.createDirectories(p.resolve("recordings")); Files.createDirectories(p.resolve("timelines")); } catch (Exception ignored) { }
        return p;
    }

    static Config get() {
        if (INSTANCE != null) return INSTANCE;
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        Config c = null;
        try { if (Files.exists(file())) c = gson.fromJson(Files.readString(file()), Config.class); } catch (Exception e) {
            System.err.println("[campfire-director] bad config, regenerating: " + e);
        }
        if (c == null) c = new Config();
        if (c.token == null || c.token.length() < 16) {
            byte[] b = new byte[24];
            new SecureRandom().nextBytes(b);
            c.token = HexFormat.of().formatHex(b);
        }
        try { Files.writeString(file(), gson.toJson(c)); } catch (Exception e) {
            System.err.println("[campfire-director] cannot write config: " + e);
        }
        return INSTANCE = c;
    }

    static void save() {
        try { Files.writeString(file(), new GsonBuilder().setPrettyPrinting().create().toJson(get())); } catch (Exception e) {
            System.err.println("[campfire-director] cannot write config: " + e);
        }
    }

    /** Resolves a client-supplied file name inside the work dir; rejects paths that escape it. */
    static Path safe(String sub, String name) {
        Path base = workDir().resolve(sub).normalize();
        Path p = base.resolve(name).normalize();
        if (!p.startsWith(base) || name.isBlank()) throw new IllegalArgumentException("file must stay inside director/" + sub);
        return p;
    }
}
