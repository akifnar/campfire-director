package dev.campfire.director;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.campfire.director.mixin.CreateWorldScreenAccess;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.network.chat.Component;
import org.lwjgl.sdl.SDLVideo;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Localhost-only line protocol (default 127.0.0.1:25599). The first line must be "auth &lt;token&gt;"
 * (token in config/campfire_director.json). Then one command per line, one reply line each, starting
 * with "OK" or "ERR". Commands run on the client thread; socket threads only wait for the result.
 */
public class DirectorClient {
    static final int MAX_CLIENTS = 4;
    static final Semaphore slots = new Semaphore(MAX_CLIENTS);
    static String[] pendingWorld = null; // name, seed
    static int pendingTicks = 0;
    static final Deque<String> chat = new ConcurrentLinkedDeque<>();

    static volatile boolean started = false;

    /** Called once by the loader entry point (Fabric, NeoForge or Forge). Returns false when disabled in the config. */
    public static boolean init() {
        if (started) return true;
        Config cfg = Config.get();
        if (!cfg.enabled) {
            System.out.println("[campfire-director] disabled in config/campfire_director.json");
            return false;
        }
        started = true;
        Studio.init();
        Thread t = new Thread(DirectorClient::serve, "campfire-director");
        t.setDaemon(true);
        t.start();
        return true;
    }

    /** A chat or system message that reached the chat box (mixin on ChatComponent). */
    public static void onChat(String text) {
        if (!started) return;
        chat.addLast(text);
        while (chat.size() > 60) chat.pollFirst();
    }

    /** End of every client tick (mixin on Minecraft.tick). */
    public static void onEndTick(Minecraft mc) {
        if (!started) return;
        Studio.tick(mc);
        LocalPlayer p = mc.player;
        // keep a spectator player next to the free camera so chunks around the shot stay loaded
        if (p != null && p.isSpectator() && (Director.mode == Director.Mode.PATH || Director.mode == Director.Mode.ORBIT || Director.mode == Director.Mode.FIXED || Director.mode == Director.Mode.SHOT) && !Director.followsSelf()) {
            double[] c = Director.cameraPose(1f);
            if (c != null) p.setPos(c[0], c[1], c[2]);
        }
        if (pendingWorld != null && mc.level != null) { pendingWorld = null; pendingTicks = 0; }
        if (pendingWorld != null && mc.gui.screen() instanceof CreateWorldScreen cws) {
            // the screen loads its data packs in the background; give it time, then retry until the world starts
            pendingTicks++;
            if (pendingTicks >= 40 && pendingTicks % 100 == 40) {
                WorldCreationUiState ui = cws.getUiState();
                ui.setName(pendingWorld[0]);
                ui.setSeed(pendingWorld[1]);
                ui.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
                ui.setDifficulty(Difficulty.PEACEFUL);
                ui.setAllowCommands(true);
                ((CreateWorldScreenAccess) cws).director$onCreate();
            }
            if (pendingTicks > 1000) { pendingWorld = null; pendingTicks = 0; }
        }
    }

    /** Interpolated player position + yaw for FOLLOW mode. */
    static double[] playerPose(float pt) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return null;
        var v = p.getVehicle() != null ? p.getVehicle() : p;
        return new double[]{ v.xo + (v.getX() - v.xo) * pt, v.yo + (v.getY() - v.yo) * pt, v.zo + (v.getZ() - v.zo) * pt,
                p.getViewYRot(pt), p.getViewXRot(pt) };
    }

    static void serve() {
        Config cfg = Config.get();
        try (ServerSocket ss = new ServerSocket(cfg.port, 8, InetAddress.getByAddress(new byte[]{127, 0, 0, 1})) /* IPv4 on purpose: NeoForge/Forge prefer IPv6, where getLoopbackAddress() is ::1 and clients dialling 127.0.0.1 are refused */) {
            System.out.println("[campfire-director] listening on 127.0.0.1:" + cfg.port);
            Studio.writeDiscoveryFile(); // only once the socket accepts connections, so clients never race it
            while (true) {
                Socket s = ss.accept();
                if (!slots.tryAcquire()) { s.close(); continue; }
                Thread c = new Thread(() -> { try { session(s, cfg.token); } finally { slots.release(); } }, "campfire-director-client");
                c.setDaemon(true);
                c.start();
            }
        } catch (Exception e) {
            System.err.println("[campfire-director] socket failed: " + e);
        }
    }

    static void session(Socket s, String token) {
        try (s;
             BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter out = new PrintWriter(s.getOutputStream(), true, StandardCharsets.UTF_8)) {
            s.setSoTimeout(15 * 60 * 1000);
            String first = in.readLine();
            if (first == null || !first.startsWith("auth ") || !MessageDigest.isEqual(
                    first.substring(5).trim().getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8))) {
                out.println("ERR auth required: first line must be 'auth <token>' from config/campfire_director.json");
                return;
            }
            out.println("OK authenticated");
            String line;
            while ((line = in.readLine()) != null) {
                final String cmd = line.trim();
                if (cmd.isEmpty()) continue;
                CompletableFuture<String> f = new CompletableFuture<>();
                Minecraft.getInstance().execute(() -> {
                    try { f.complete(handle(cmd)); }
                    catch (Usage u) { f.complete("ERR usage: " + u.getMessage()); }
                    catch (Throwable e) { f.complete("ERR " + e.getClass().getSimpleName() + ": " + e.getMessage()); }
                });
                String r;
                try { r = f.get(15, TimeUnit.SECONDS); } catch (Exception e) { r = "ERR timeout (game busy or paused on a loading screen)"; }
                out.println(r.replace('\n', ' '));
            }
        } catch (Exception ignored) { }
    }

    static final class Usage extends RuntimeException { Usage(String m) { super(m); } }

    static void need(String[] a, int n, String usage) { if (a.length < n) throw new Usage(usage); }

    static double d(String s) { return Double.parseDouble(s); }

    static double secs(String s) {
        double v = d(s);
        if (!(v > 0) || v > 3600) throw new Usage("seconds must be between 0 and 3600");
        return v;
    }

    static List<double[]> parseKeys(String[] a, int from) {
        List<double[]> k = new ArrayList<>();
        for (int i = from; i < a.length; i++) {
            String[] c = a[i].split(",");
            if (c.length < 3) throw new Usage("keyframe must be x,y,z[,yaw,pitch]: " + a[i]);
            double[] v = new double[5];
            for (int j = 0; j < 5; j++) v[j] = j < c.length ? d(c[j]) : 0;
            k.add(v);
        }
        if (k.isEmpty()) throw new Usage("at least one keyframe x,y,z,yaw,pitch");
        Director.unwrapYaw(k);
        return k;
    }

    static KeyMapping key(Minecraft mc, String n) {
        return switch (n) {
            case "forward" -> mc.options.keyUp; case "back" -> mc.options.keyDown;
            case "left" -> mc.options.keyLeft; case "right" -> mc.options.keyRight;
            case "jump" -> mc.options.keyJump; case "sprint" -> mc.options.keySprint;
            case "sneak" -> mc.options.keyShift; case "attack" -> mc.options.keyAttack;
            case "use" -> mc.options.keyUse; case "inventory" -> mc.options.keyInventory;
            default -> throw new Usage("key: forward|back|left|right|jump|sprint|sneak|attack|use|inventory");
        };
    }

    static String status(Minecraft mc) {
        JsonObject o = new JsonObject();
        LocalPlayer p = mc.player;
        o.addProperty("screen", mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getSimpleName());
        o.addProperty("fps", mc.getFps());
        o.addProperty("inWorld", p != null);
        o.addProperty("camera", Director.mode.name());
        o.addProperty("recording", Recorder.on);
        o.addProperty("performing", Performance.running);
        if (p != null) {
            o.addProperty("x", p.getX()); o.addProperty("y", p.getY()); o.addProperty("z", p.getZ());
            o.addProperty("yaw", p.getYRot()); o.addProperty("pitch", p.getXRot());
            o.addProperty("dimension", p.level().dimension().identifier().toString());
            o.addProperty("dayTime", p.level().getOverworldClockTime());
            o.addProperty("spectator", p.isSpectator());
            o.addProperty("health", p.getHealth());
        }
        if (mc.getSingleplayerServer() != null) o.addProperty("mspt", mc.getSingleplayerServer().getCurrentSmoothedTickTime());
        return "OK " + o;
    }

    static final String HELP = "ping status chatlog cmd chat hud persp fov sens win winpos focus esc pause title openworld newworld levels "
            + "fixed path pathloop pathlook orbit follow camoff camdone showplayer key releaseall turn lookat shaders dh shaderpack "
            + "packs packlist rec screenshot perform performstop performing puppet nochat awake panel timeline point kf shotcfg template shot";

    static String handle(String line) throws Exception {
        Minecraft mc = Minecraft.getInstance();
        String[] a = line.split("\\s+");
        String rest = line.contains(" ") ? line.substring(line.indexOf(' ') + 1).trim() : "";
        LocalPlayer p = mc.player;
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "ping": return "OK pong";
            case "help": return "OK " + HELP;
            case "perform": need(a, 2, "perform <timeline-file-in-director/timelines | inline JSON>"); return Performance.start(rest);
            case "performstop": return Performance.stop();
            case "performing": return Performance.running ? "OK running" : "OK done";
            case "puppet": need(a, 2, "puppet 0|1"); Director.puppet = a[1].equals("1"); return "OK";
            case "nochat": need(a, 2, "nochat 0|1"); Director.hideChat = a[1].equals("1"); return "OK";
            case "chatlog": { String r = "OK " + String.join(" | ", chat); chat.clear(); return r; }
            case "status": return status(mc);
            case "cmd": {
                need(a, 2, "cmd <minecraft command>");
                if (p == null) return "ERR not in a world";
                p.connection.sendCommand(rest.startsWith("/") ? rest.substring(1) : rest); return "OK";
            }
            case "chat": need(a, 2, "chat <message>"); if (p == null) return "ERR not in a world"; p.connection.sendChat(rest); return "OK";
            case "hud": need(a, 2, "hud 0|1"); if (mc.gui.hud.isHidden() != a[1].equals("0")) mc.gui.hud.toggle(); return "OK";
            case "persp": need(a, 2, "persp 0|1|2"); mc.options.setCameraType(CameraType.values()[Math.floorMod(Integer.parseInt(a[1]), 3)]); return "OK";
            case "fov": need(a, 2, "fov 30-110"); mc.options.fov().set(Math.max(30, Math.min(110, Integer.parseInt(a[1])))); return "OK";
            case "sens": need(a, 2, "sens 0.0-1.0"); mc.options.sensitivity().set(Math.max(0, Math.min(1, d(a[1])))); return "OK";
            case "win": need(a, 3, "win <width> <height>"); SDLVideo.SDL_SetWindowSize(mc.getWindow().handle(), Integer.parseInt(a[1]), Integer.parseInt(a[2])); return "OK";
            case "winpos": need(a, 3, "winpos <x> <y>"); SDLVideo.SDL_SetWindowPosition(mc.getWindow().handle(), Integer.parseInt(a[1]), Integer.parseInt(a[2])); return "OK";
            case "focus": SDLVideo.SDL_RaiseWindow(mc.getWindow().handle()); return "OK";
            case "esc": mc.gui.setScreen(null); return "OK";
            case "pause": mc.pauseGame(false); return "OK";
            case "title": if (mc.level != null) { mc.level.disconnect(Component.empty()); mc.disconnect(new TitleScreen(), false); } else mc.gui.setScreen(new TitleScreen()); return "OK";
            case "openworld": need(a, 2, "openworld <folder name from 'levels'>"); mc.createWorldOpenFlows().openWorld(rest, () -> mc.gui.setScreen(new TitleScreen())); return "OK";
            case "newworld": { // creative, peaceful, cheats on
                need(a, 2, "newworld <name> [seed]");
                pendingWorld = new String[]{a[1], a.length > 2 ? a[2] : ""}; pendingTicks = 0;
                CreateWorldScreen.openFresh(mc, () -> mc.gui.setScreen(new TitleScreen()));
                return "OK";
            }
            case "levels": {
                StringBuilder sb = new StringBuilder("OK");
                for (var c : mc.getLevelSource().findLevelCandidates()) sb.append(' ').append(c.directoryName());
                return sb.toString();
            }
            case "fixed": need(a, 2, "fixed x,y,z,yaw,pitch"); Director.keys = parseKeys(a, 1); Director.lookAt = null; Director.mode = Director.Mode.FIXED; return "OK";
            case "path": case "pathloop": {
                need(a, 4, a[0] + " <secs> <ease 0|1> x,y,z,yaw,pitch x,y,z,yaw,pitch ...");
                Director.seconds = secs(a[1]); Director.ease = a[2].equals("1");
                Director.keys = parseKeys(a, 3); Director.lookAt = null; Director.loop = a[0].equalsIgnoreCase("pathloop");
                Director.startNanos = System.nanoTime(); Director.mode = Director.Mode.PATH; return "OK";
            }
            case "pathlook": {
                need(a, 5, "pathlook <secs> <ease 0|1> tx,ty,tz x,y,z x,y,z ...");
                Director.seconds = secs(a[1]); Director.ease = a[2].equals("1");
                String[] tc = a[3].split(",");
                if (tc.length < 3) throw new Usage("look target must be x,y,z");
                Director.lookAt = new double[]{d(tc[0]), d(tc[1]), d(tc[2])};
                Director.keys = parseKeys(a, 4); Director.loop = false;
                Director.startNanos = System.nanoTime(); Director.mode = Director.Mode.PATH; return "OK";
            }
            case "orbit": {
                need(a, 9, "orbit <cx> <cy> <cz> <radius> <height> <secs> <startDeg> <endDeg> [ease 0|1]");
                Director.orbit = new double[]{d(a[1]), d(a[2]), d(a[3]), d(a[4]), d(a[5]), d(a[7]), d(a[8])};
                Director.seconds = secs(a[6]); Director.ease = a.length > 9 && a[9].equals("1"); Director.loop = false;
                Director.startNanos = System.nanoTime(); Director.mode = Director.Mode.ORBIT; return "OK";
            }
            case "follow": {
                need(a, 6, "follow <right> <up> <forward> <lookUp> <lookAhead>");
                Director.follow = new double[]{d(a[1]), d(a[2]), d(a[3]), d(a[4]), d(a[5])};
                Director.mode = Director.Mode.FOLLOW; return "OK";
            }
            case "camoff": Director.mode = Director.Mode.NONE; Director.lookAt = null; return "OK";
            case "camdone": return Director.finished() || Director.mode == Director.Mode.NONE || Director.scrubbing() ? "OK done" : String.format(Locale.ROOT, "OK running %.2f", Director.progress());
            case "showplayer": need(a, 2, "showplayer 0|1"); Director.showPlayer = a[1].equals("1"); return "OK";
            case "key": {
                need(a, 3, "key <name> down|up|click");
                KeyMapping k = key(mc, a[1]);
                switch (a[2]) {
                    case "click" -> KeyMapping.click(InputConstants.getKey(k.saveString()));
                    case "down", "up" -> k.setDown(a[2].equals("down"));
                    default -> throw new Usage("key <name> down|up|click");
                }
                return "OK";
            }
            case "releaseall": KeyMapping.releaseAll(); return "OK";
            case "turn": {
                need(a, 4, "turn <yaw> <pitch> <secs>");
                if (p == null) return "ERR not in a world";
                double fy = p.getYRot(), ty = d(a[1]);
                while (ty - fy > 180) ty -= 360; while (ty - fy < -180) ty += 360;
                Director.turn = new double[]{fy, p.getXRot(), ty, Math.max(-90, Math.min(90, d(a[2]))), System.nanoTime(), Math.max(0.01, Math.min(3600, d(a[3])))};
                return "OK";
            }
            case "lookat": {
                need(a, 4, "lookat <x> <y> <z> [secs]");
                if (p == null) return "ERR not in a world";
                double[] o = {p.getX(), p.getEyeY(), p.getZ(), 0, 0};
                Director.aim(o, d(a[1]), d(a[2]), d(a[3]));
                return handle("turn " + o[3] + " " + o[4] + " " + (a.length > 4 ? a[4] : "0.01"));
            }
            case "shaders": need(a, 2, "shaders 0|1"); return Compat.shaders(a[1].equals("1"));
            case "dh": need(a, 2, "dh 0|1"); return Compat.dh(a[1].equals("1"));
            case "shaderpack": need(a, 2, "shaderpack <file name in shaderpacks>"); return Compat.shaderPack(rest);
            case "packs": {
                need(a, 2, "packs id1,id2,... (full selected list, bottom to top; see packlist)");
                mc.getResourcePackRepository().setSelected(List.of(rest.split(",")));
                mc.options.updateResourcePacks(mc.getResourcePackRepository());
                return "OK";
            }
            case "packlist": return "OK " + String.join(",", mc.getResourcePackRepository().getSelectedIds());
            case "panel": if (a.length > 1) StudioScreen.tab = Math.max(0, Math.min(StudioScreen.TABS.length - 1, Integer.parseInt(a[1]))); Studio.openPanel(mc); return "OK";
            case "timeline": Studio.openTimeline(mc); return "OK";
            case "point": {
                need(a, 2, "point add|undo|clear|list|preview 0|1|invideo 0|1");
                switch (a[1]) {
                    case "add" -> Editor.addKeyAtEnd(Studio.camera(mc));
                    case "undo" -> Editor.removeLast();
                    case "clear" -> Editor.clear();
                    case "preview" -> { need(a, 3, "point preview 0|1"); Studio.preview = a[2].equals("1"); }
                    case "invideo" -> { need(a, 3, "point invideo 0|1"); Studio.previewInVideo = a[2].equals("1"); }
                    default -> { }
                }
                return "OK points=" + Editor.shot.keys.size();
            }
            case "kf": {
                need(a, 2, "kf list | kf add <x> <y> <z> [yaw] [pitch] [secs] | kf at <secs> (key from the current camera) | kf set <i> t=|fov=|roll=|ease=|x=|y=|z=|yaw=|pitch= ... | kf del <i>");
                switch (a[1]) {
                    case "list": {
                        StringBuilder b = new StringBuilder("OK " + Editor.shot);
                        for (int i = 0; i < Editor.shot.keys.size(); i++) {
                            Shot.Key k = Editor.shot.keys.get(i);
                            b.append(String.format(Locale.ROOT, " | %d t=%.2f x=%.1f y=%.1f z=%.1f yaw=%.1f pitch=%.1f roll=%.1f fov=%.0f ease=%s", i, k.t, k.x, k.y, k.z, k.yaw, k.pitch, k.roll, k.fov, k.ease));
                        }
                        return b.toString();
                    }
                    case "add": {
                        need(a, 5, "kf add <x> <y> <z> [yaw] [pitch] [secs]");
                        double[] cam = Studio.camera(mc);
                        // yaw/pitch may be '_' (or left out) to keep the camera's current direction
                        double[] c = {d(a[2]), d(a[3]), d(a[4]), a.length > 5 && !a[5].equals("_") ? d(a[5]) : cam[3], a.length > 6 && !a[6].equals("_") ? d(a[6]) : cam[4]};
                        if (a.length > 7) Editor.setKeyAt(d(a[7]), c); else Editor.addKeyAtEnd(c);
                        return "OK key " + Editor.selected + " of " + Editor.shot.keys.size();
                    }
                    case "at": need(a, 3, "kf at <secs>"); Editor.setKeyAt(d(a[2]), Studio.camera(mc)); return "OK key " + Editor.selected;
                    case "del": {
                        need(a, 3, "kf del <i>");
                        int i = Integer.parseInt(a[2]);
                        if (i < 0 || i >= Editor.shot.keys.size()) throw new Usage("no key " + i + "; try 'kf list'");
                        Editor.selected = i; Editor.removeSelected(); Editor.shot.normalize();
                        return "OK keys=" + Editor.shot.keys.size();
                    }
                    case "set": {
                        need(a, 4, "kf set <i> field=value ...");
                        int i = Integer.parseInt(a[2]);
                        if (i < 0 || i >= Editor.shot.keys.size()) throw new Usage("no key " + i + "; try 'kf list'");
                        Shot.Key k = Editor.shot.keys.get(i);
                        for (int j = 3; j < a.length; j++) {
                            String[] kv = a[j].split("=", 2);
                            if (kv.length != 2) throw new Usage("expected field=value, got " + a[j]);
                            switch (kv[0]) {
                                case "t" -> { Editor.selected = i; Editor.moveSelected(d(kv[1])); }
                                case "fov" -> k.fov = Math.max(0, Math.min(170, d(kv[1])));
                                case "roll" -> k.roll = d(kv[1]);
                                case "ease" -> { if (!List.of("linear", "smooth", "in", "out").contains(kv[1])) throw new Usage("ease is linear|smooth|in|out"); k.ease = kv[1]; }
                                case "x" -> k.x = d(kv[1]);
                                case "y" -> k.y = d(kv[1]);
                                case "z" -> k.z = d(kv[1]);
                                case "yaw" -> k.yaw = d(kv[1]);
                                case "pitch" -> k.pitch = d(kv[1]);
                                default -> throw new Usage("unknown field " + kv[0]);
                            }
                        }
                        Editor.shot.normalize();
                        return "OK";
                    }
                    default: throw new Usage("kf list|at|set|del");
                }
            }
            case "shotcfg": {
                need(a, 3, "shotcfg lookat none|me|here|<player>|x,y,z | shotcfg shake <0-1> | shotcfg smooth 0|1 | shotcfg length <secs> | shotcfg name <name>");
                switch (a[1]) {
                    case "lookat" -> {
                        Editor.shot.lookAtPoint = null; Editor.shot.lookAtEntity = null;
                        switch (a[2]) {
                            case "none" -> { }
                            case "me" -> Editor.shot.lookAtEntity = "@self";
                            case "here" -> Editor.shot.lookAtPoint = Studio.subject(mc);
                            default -> {
                                if (a[2].contains(",")) { String[] c = a[2].split(","); Editor.shot.lookAtPoint = new double[]{d(c[0]), d(c[1]), d(c[2])}; }
                                else Editor.shot.lookAtEntity = a[2];
                            }
                        }
                    }
                    case "shake" -> Editor.shot.shake = Math.max(0, Math.min(1, d(a[2])));
                    case "smooth" -> Editor.shot.smoothEnds = a[2].equals("1");
                    case "length" -> Editor.setLength(secs(a[2]));
                    case "name" -> Editor.shot.name = a[2].replaceAll("[^A-Za-z0-9._-]", "_");
                    default -> throw new Usage("shotcfg lookat|shake|smooth|length|name");
                }
                return "OK " + Editor.shot;
            }
            case "template": {
                need(a, 2, "template <" + String.join("|", Templates.NAMES) + "> [secs] [scale] [play|record]");
                if (!Templates.NAMES.contains(a[1])) throw new Usage("templates: " + String.join(", ", Templates.NAMES));
                double[] subject = Studio.subject(mc), cam = Studio.camera(mc);
                if (subject == null) throw new Usage("join a world first");
                Editor.loadTemplate(a[1], subject, cam, a.length > 2 ? secs(a[2]) : 10, a.length > 3 ? d(a[3]) : 1);
                if (a.length > 4) { String err = Editor.play(a[4].equals("record"), false); if (err != null) return "ERR " + err; }
                return "OK " + Editor.shot;
            }
            case "shot": {
                need(a, 2, "shot play|record [secs] | shot save [name] | shot load <name> | shot list | shot stop");
                switch (a[1]) {
                    case "play", "record" -> {
                        if (a.length > 2) Editor.setLength(secs(a[2]));
                        String err = Editor.play(a[1].equals("record"), false);
                        return err == null ? "OK " + Editor.shot : "ERR " + err;
                    }
                    case "save" -> { if (a.length > 2) Editor.shot.name = a[2].replaceAll("[^A-Za-z0-9._-]", "_"); Editor.shot.save(); return "OK saved " + Editor.shot.name; }
                    case "load" -> { need(a, 3, "shot load <name>"); Editor.load(a[2]); return "OK " + Editor.shot; }
                    case "list" -> { return "OK " + String.join(" ", Shot.list()); }
                    case "stop" -> { Studio.stop(); return "OK"; }
                    default -> throw new Usage("shot play|record|save|load|list|stop");
                }
            }
            case "awake": need(a, 2, "awake 0|1  (keep the game running in the background)"); Studio.keepAwake = a[1].equals("1"); return "OK";
            case "rec": {
                need(a, 2, "rec start <name> [fps] | rec stop | rec status");
                return switch (a[1]) {
                    case "start" -> { need(a, 3, "rec start <name> [fps]"); yield Recorder.start(a[2], a.length > 3 ? Integer.parseInt(a[3]) : 60); }
                    case "stop" -> Recorder.stop();
                    default -> Recorder.status();
                };
            }
            case "screenshot": {
                String name = (a.length > 1 ? a[1] : "director-" + System.currentTimeMillis()).replaceAll("[^A-Za-z0-9._-]", "_");
                if (!name.endsWith(".png")) name += ".png";
                Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> {});
                return "OK " + mc.gameDirectory.toPath().resolve("screenshots").resolve(name);
            }
            default: return "ERR unknown command; try 'help'";
        }
    }

    /** Performances and smooth player turns, applied every rendered frame (called from GameRendererMixin). */
    public static void onFrame() {
        if (!started) return;
        Performance.frame();
        double[] tr = Director.turn;
        LocalPlayer p = Minecraft.getInstance().player;
        if (tr == null || p == null) return;
        double u = Math.min(1, (System.nanoTime() - tr[4]) / 1e9 / tr[5]);
        double e = u * u * (3 - 2 * u);
        float yaw = (float) (tr[0] + (tr[2] - tr[0]) * e), pitch = (float) (tr[1] + (tr[3] - tr[1]) * e);
        p.setYRot(yaw); p.setXRot(pitch); p.yRotO = yaw; p.xRotO = pitch;
        p.setYHeadRot(yaw); p.yBodyRot = yaw;
        if (u >= 1) Director.turn = null;
    }
}
