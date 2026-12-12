package dev.campfire.director;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A camera move made of timed keyframes. Pure math, no Minecraft classes, so it is shared unchanged
 * between the 1.21.1 and 26.x builds. Saved as JSON in director/shots/.
 */
public final class Shot {
    /** One keyframe. fov 0 = keep the player's field of view. ease shapes the segment that starts here. */
    public static final class Key {
        public double t, x, y, z, yaw, pitch, roll, fov;
        public String ease = "linear"; // linear | smooth | in | out

        public Key() { }

        public Key(double t, double x, double y, double z, double yaw, double pitch) {
            this.t = t; this.x = x; this.y = y; this.z = z; this.yaw = yaw; this.pitch = pitch;
        }

        Key copy() {
            Key k = new Key(t, x, y, z, yaw, pitch);
            k.roll = roll; k.fov = fov; k.ease = ease;
            return k;
        }
    }

    public String name = "shot";
    public List<Key> keys = new ArrayList<>();
    /** Ease the whole move in and out (on top of per-key easing). */
    public boolean smoothEnds = true;
    /** Optional look-at target: a fixed point, or the player with this name ("@self" = you). */
    public double[] lookAtPoint = null;
    public String lookAtEntity = null;
    /** Handheld camera shake, 0 = none, 1 = strong. */
    public double shake = 0;

    /** The player's own field of view, kept current by Studio; keys with fov 0 blend from this. */
    public static volatile double defaultFov = 70;

    public double duration() { return keys.isEmpty() ? 0 : keys.get(keys.size() - 1).t; }

    public Shot copy() {
        Shot s = new Shot();
        s.name = name; s.smoothEnds = smoothEnds; s.shake = shake; s.lookAtEntity = lookAtEntity;
        s.lookAtPoint = lookAtPoint == null ? null : lookAtPoint.clone();
        for (Key k : keys) s.keys.add(k.copy());
        return s;
    }

    /** Sorts keys by time and unwraps yaw so turns take the short way round. */
    public void normalize() {
        keys.sort((a, b) -> Double.compare(a.t, b.t));
        // the shot always starts at its first key
        if (!keys.isEmpty() && keys.get(0).t != 0) { double t0 = keys.get(0).t; for (Key k : keys) k.t -= t0; }
        for (int i = 1; i < keys.size(); i++) {
            double prev = keys.get(i - 1).yaw, y = keys.get(i).yaw;
            while (y - prev > 180) y -= 360;
            while (y - prev < -180) y += 360;
            keys.get(i).yaw = y;
        }
    }

    /** Spreads keys evenly over the given length, keeping their order. */
    public void retime(double seconds) {
        int n = keys.size();
        for (int i = 0; i < n; i++) keys.get(i).t = n == 1 ? 0 : seconds * i / (n - 1);
    }

    static double ease(String mode, double u) {
        switch (mode == null ? "linear" : mode) {
            case "smooth": return u * u * (3 - 2 * u);
            case "in": return u * u;
            case "out": return 1 - (1 - u) * (1 - u);
            default: return u;
        }
    }

    static double catmull(double p0, double p1, double p2, double p3, double t) {
        double t2 = t * t, t3 = t2 * t;
        return 0.5 * (2 * p1 + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2 + (-p0 + 3 * p1 - 3 * p2 + p3) * t3);
    }

    /**
     * Pose at a time in seconds: x, y, z, yaw, pitch, roll, fov (fov 0 = default).
     * Look-at and shake are applied by the caller, which knows where entities are.
     */
    public double[] pose(double time) {
        int n = keys.size();
        if (n == 0) return null;
        if (n == 1) { Key k = keys.get(0); return new double[]{k.x, k.y, k.z, k.yaw, k.pitch, k.roll, k.fov}; }
        double d = duration();
        double t = Math.max(0, Math.min(d, time));
        if (smoothEnds && d > 0) { double u = t / d; t = d * (u * u * (3 - 2 * u)); }
        int i = 0;
        while (i < n - 2 && keys.get(i + 1).t <= t) i++;
        Key a = keys.get(i), b = keys.get(i + 1);
        double span = b.t - a.t;
        double u = span <= 1e-9 ? 1 : (t - a.t) / span;
        u = ease(a.ease, Math.max(0, Math.min(1, u)));
        Key p0 = keys.get(Math.max(i - 1, 0)), p3 = keys.get(Math.min(i + 2, n - 1));
        double[] out = new double[7];
        out[0] = catmull(p0.x, a.x, b.x, p3.x, u);
        out[1] = catmull(p0.y, a.y, b.y, p3.y, u);
        out[2] = catmull(p0.z, a.z, b.z, p3.z, u);
        out[3] = catmull(p0.yaw, a.yaw, b.yaw, p3.yaw, u);
        out[4] = catmull(p0.pitch, a.pitch, b.pitch, p3.pitch, u);
        out[5] = catmull(p0.roll, a.roll, b.roll, p3.roll, u);
        // fov 0 means "normal": blend from the player's own fov so zooms never jump
        double fa = a.fov > 0 ? a.fov : defaultFov, fb = b.fov > 0 ? b.fov : defaultFov;
        out[6] = (a.fov <= 0 && b.fov <= 0) ? 0 : fa + (fb - fa) * u;
        return out;
    }

    /** Smooth pseudo-random wobble for a handheld look; amplitude in degrees. */
    static double[] shake(double time, double amount) {
        if (amount <= 0) return new double[]{0, 0, 0};
        double a = amount * 1.6;
        double yaw = a * (Math.sin(time * 1.7) * 0.6 + Math.sin(time * 3.1 + 1.3) * 0.3 + Math.sin(time * 7.3 + 0.4) * 0.1);
        double pitch = a * (Math.sin(time * 1.3 + 2.1) * 0.6 + Math.sin(time * 2.9 + 0.7) * 0.3 + Math.sin(time * 6.1 + 1.9) * 0.1);
        double roll = a * 0.5 * (Math.sin(time * 1.1 + 0.5) * 0.7 + Math.sin(time * 4.3) * 0.3);
        return new double[]{yaw, pitch, roll};
    }

    // ---- saving and loading

    static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    static Path file(String name) {
        String clean = name.replaceAll("[^A-Za-z0-9._-]", "_");
        return Config.safe("shots", clean.endsWith(".json") ? clean : clean + ".json");
    }

    public void save() throws Exception {
        Path f = file(name);
        Files.createDirectories(f.getParent());
        Files.writeString(f, GSON.toJson(this));
    }

    public static Shot load(String name) throws Exception {
        Shot s = GSON.fromJson(Files.readString(file(name)), Shot.class);
        if (s.keys == null) s.keys = new ArrayList<>();
        s.normalize();
        return s;
    }

    public static List<String> list() {
        List<String> out = new ArrayList<>();
        try (var st = Files.list(Config.workDir().resolve("shots"))) {
            st.filter(p -> p.toString().endsWith(".json")).forEach(p -> out.add(p.getFileName().toString().replaceAll("\\.json$", "")));
        } catch (Exception ignored) { }
        out.sort(String::compareTo);
        return out;
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "%s: %d keys, %.1f s%s%s", name, keys.size(), duration(),
                lookAtEntity != null ? ", looking at " + lookAtEntity : lookAtPoint != null ? ", looking at a point" : "",
                shake > 0 ? String.format(Locale.ROOT, ", shake %.1f", shake) : "");
    }
}
