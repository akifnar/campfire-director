package dev.campfire.director;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Plays a timeline JSON frame by frame on the render thread:
 * {"duration":12,"humanize":1,
 *  "look":[[0,-90,5],[2,"at",x,y,z],...],   // eased turns between keys; "at" aims at a point
 *  "keys":[[0.5,"forward",1],[3,"forward",0],[4,"attack","click"]],
 *  "cmds":[[0,"cmd time set 1000"],...]}     // any director command line
 */
public final class Performance {
    record Look(double t, boolean at, double a, double b, double c) {}
    record Ev(double t, String a, String b) {}

    static List<Look> looks = new ArrayList<>();
    static List<Ev> events = new ArrayList<>();
    static int next;
    static double duration, human;
    static long start;
    static volatile boolean running;

    /** arg is either inline JSON ("{...}") or a file name inside director/timelines. */
    public static String start(String arg) throws Exception {
        String json = arg.trim().startsWith("{") ? arg : Files.readString(Config.safe("timelines", arg.trim()));
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        duration = o.has("duration") ? o.get("duration").getAsDouble() : 10;
        human = o.has("humanize") ? o.get("humanize").getAsDouble() : 1;
        looks = new ArrayList<>(); events = new ArrayList<>();
        if (o.has("look")) for (JsonElement e : o.getAsJsonArray("look")) {
            JsonArray a = e.getAsJsonArray();
            if (a.get(1).isJsonPrimitive() && a.get(1).getAsJsonPrimitive().isString())
                looks.add(new Look(a.get(0).getAsDouble(), true, a.get(2).getAsDouble(), a.get(3).getAsDouble(), a.get(4).getAsDouble()));
            else looks.add(new Look(a.get(0).getAsDouble(), false, a.get(1).getAsDouble(), a.get(2).getAsDouble(), 0));
        }
        if (o.has("keys")) for (JsonElement e : o.getAsJsonArray("keys")) {
            JsonArray a = e.getAsJsonArray();
            String v = a.get(2).isJsonPrimitive() && a.get(2).getAsJsonPrimitive().isNumber() ? (a.get(2).getAsInt() == 1 ? "down" : "up") : a.get(2).getAsString();
            events.add(new Ev(a.get(0).getAsDouble(), "key " + a.get(1).getAsString() + " " + v, null));
        }
        if (o.has("cmds")) for (JsonElement e : o.getAsJsonArray("cmds")) {
            JsonArray a = e.getAsJsonArray();
            events.add(new Ev(a.get(0).getAsDouble(), a.get(1).getAsString(), null));
        }
        events.sort((x, y) -> Double.compare(x.t, y.t));
        looks.sort((x, y) -> Double.compare(x.t, y.t));
        next = 0; start = System.nanoTime(); running = true; Director.puppet = true;
        return "OK " + looks.size() + " looks, " + events.size() + " events";
    }

    public static String stop() {
        running = false;
        Director.puppet = false;
        try { DirectorClient.handle("releaseall"); } catch (Exception ignored) {}
        return "OK";
    }

    static double[] angle(Look l, LocalPlayer p) {
        if (!l.at) return new double[]{l.a, l.b};
        double[] o = {p.getX(), p.getEyeY(), p.getZ(), 0, 0};
        Director.aim(o, l.a, l.b, l.c);
        return new double[]{o[3], o[4]};
    }

    /** Called every rendered frame. */
    public static void frame() {
        if (!running) return;
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) { running = false; return; }
        double t = (System.nanoTime() - start) / 1e9;
        while (next < events.size() && events.get(next).t <= t) {
            try { DirectorClient.handle(events.get(next).a); } catch (Exception e) { System.err.println("[campfire-director] " + e); }
            next++;
        }
        if (!looks.isEmpty()) {
            int i = 0;
            while (i < looks.size() - 1 && looks.get(i + 1).t <= t) i++;
            double[] a = angle(looks.get(i), p);
            double yaw = a[0], pitch = a[1];
            if (i < looks.size() - 1 && t > looks.get(i).t) {
                Look n = looks.get(i + 1);
                double[] b = angle(n, p);
                double u = (t - looks.get(i).t) / (n.t - looks.get(i).t);
                double e = 0.5 - 0.5 * Math.cos(Math.PI * Math.min(1, u));   // human-like ease in/out
                double dy = b[0] - a[0];
                while (dy > 180) dy -= 360; while (dy < -180) dy += 360;
                yaw = a[0] + dy * e; pitch = a[1] + (b[1] - a[1]) * e;
            }
            // small hand drift so the view never looks locked
            yaw += human * (0.45 * Math.sin(1.3 * t) + 0.25 * Math.sin(2.9 * t + 1.1) + 0.1 * Math.sin(6.1 * t));
            pitch += human * (0.3 * Math.sin(1.1 * t + 2.0) + 0.15 * Math.sin(3.7 * t) + 0.06 * Math.sin(7.3 * t));
            float fy = (float) yaw, fp = (float) Math.max(-89, Math.min(89, pitch));
            p.setYRot(fy); p.setXRot(fp); p.yRotO = fy; p.xRotO = fp; p.setYHeadRot(fy);
        }
        if (t >= duration) stop();
    }
}
