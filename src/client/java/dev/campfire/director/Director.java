package dev.campfire.director;

import java.util.ArrayList;
import java.util.List;

/** Camera state shared between the socket thread, the client tick and the render thread. */
public final class Director {
    public enum Mode { NONE, FIXED, PATH, ORBIT, FOLLOW, SHOT }

    public static volatile Mode mode = Mode.NONE;
    public static volatile boolean showPlayer = false;
    public static volatile boolean puppet = false;
    public static volatile boolean hideChat = false;

    // PATH: keyframes x,y,z,yaw,pitch; optional look target
    static volatile List<double[]> keys = new ArrayList<>();
    static volatile double[] lookAt = null;
    static volatile double seconds = 5;
    static volatile boolean ease = true;
    static volatile long startNanos = 0;
    static volatile boolean loop = false;

    // ORBIT: cx,cy,cz,radius,height,startDeg,endDeg
    static volatile double[] orbit = null;

    // FOLLOW: right, up, forward offsets in the player's frame, look height
    static volatile double[] follow = null;

    // Player rotation smoothing (applied per frame)
    static volatile double[] turn = null; // fromYaw, fromPitch, toYaw, toPitch, startNanos, seconds

    // SHOT: a timed keyframe move (see Shot); roll and fov for the current frame
    static volatile Shot shot = null;
    public static volatile double roll = 0;
    /** Field of view for this frame, 0 = the player's own setting. */
    public static volatile double fov = 0;

    /** >= 0 while the timeline shows a frozen frame of the shot instead of playing it. */
    public static volatile double scrubTime = -1;

    public static boolean scrubbing() { return mode == Mode.SHOT && scrubTime >= 0; }

    public static void scrubShot(Shot s, double t) {
        Shot c = s.copy();
        c.normalize();
        shot = c;
        scrubTime = t;
        mode = Mode.SHOT;
    }

    public static void playShot(Shot s) { playShot(s, 0); }

    /** Plays a shot starting `from` seconds in, with exactly the timing the timeline preview shows. */
    public static void playShot(Shot s, double from) {
        scrubTime = -1;
        Shot c = s.copy();
        c.normalize();
        shot = c;
        seconds = Math.max(0.05, c.duration());
        loop = false;
        startNanos = System.nanoTime() - (long) (Math.max(0, from) * 1e9);
        mode = Mode.SHOT;
    }

    /** Seconds into the current shot (or path/orbit). */
    public static double elapsed() { return (System.nanoTime() - startNanos) / 1e9; }

    /** A shot that watches the player must not drag the (spectator) player along with the camera. */
    public static boolean followsSelf() {
        Shot s = shot;
        return mode == Mode.SHOT && s != null && "@self".equals(s.lookAtEntity);
    }

    public static boolean overrideActive() { return mode != Mode.NONE; }

    public static double progress() {
        if (mode == Mode.SHOT) return Math.max(0, Math.min(1, scrubTime >= 0 ? 1 : elapsed() / Math.max(0.001, seconds)));
        double t = (System.nanoTime() - startNanos) / 1e9 / Math.max(0.001, seconds);
        if (loop) t = t - Math.floor(t);
        t = Math.max(0, Math.min(1, t));
        return ease ? t * t * (3 - 2 * t) : t;
    }

    public static boolean finished() {
        if (scrubbing()) return false;
        return !loop && (mode == Mode.PATH || mode == Mode.ORBIT || mode == Mode.SHOT) && (System.nanoTime() - startNanos) / 1e9 >= seconds;
    }

    /** Returns x,y,z,yaw,pitch for this frame, or null when the camera is not overridden. */
    public static double[] cameraPose(float partialTick) {
        roll = 0;
        fov = 0;
        switch (mode) {
            case SHOT: {
                Shot s = shot;
                if (s == null) return null;
                double time = scrubTime >= 0 ? scrubTime : Math.min((System.nanoTime() - startNanos) / 1e9, s.duration());
                double[] p = s.pose(time);
                if (p == null) return null;
                double[] target = lookTarget(s, partialTick);
                if (target != null) aim(p, target[0], target[1], target[2]);
                double[] w = Shot.shake(time, s.shake);
                p[3] += w[0]; p[4] += w[1]; p[5] += w[2];
                roll = p[5];
                fov = p[6];
                return p;
            }
            case FIXED: {
                return keys.isEmpty() ? null : keys.get(0).clone();
            }
            case PATH: {
                List<double[]> k = keys;
                if (k.size() < 2) return k.isEmpty() ? null : k.get(0).clone();
                double t = progress() * (k.size() - 1);
                int i = Math.min((int) Math.floor(t), k.size() - 2);
                double u = t - i;
                double[] p0 = k.get(Math.max(i - 1, 0)), p1 = k.get(i), p2 = k.get(i + 1), p3 = k.get(Math.min(i + 2, k.size() - 1));
                double[] out = new double[5];
                for (int c = 0; c < 5; c++) out[c] = catmull(p0[c], p1[c], p2[c], p3[c], u);
                if (lookAt != null) aim(out, lookAt[0], lookAt[1], lookAt[2]);
                return out;
            }
            case ORBIT: {
                double[] o = orbit;
                double a = Math.toRadians(o[5] + (o[6] - o[5]) * progress());
                double[] out = { o[0] + Math.cos(a) * o[3], o[1] + o[4], o[2] + Math.sin(a) * o[3], 0, 0 };
                aim(out, o[0], o[1], o[2]);
                return out;
            }
            case FOLLOW: {
                double[] f = follow;
                double[] pp = DirectorClient.playerPose(partialTick);
                if (pp == null) return null;
                double yaw = Math.toRadians(pp[3]);
                double fx = -Math.sin(yaw), fz = Math.cos(yaw); // forward
                double rx = -fz, rz = fx;                         // right
                double[] out = { pp[0] + rx * f[0] + fx * f[2], pp[1] + f[1], pp[2] + rz * f[0] + fz * f[2], 0, 0 };
                aim(out, pp[0] + fx * f[4], pp[1] + f[3], pp[2] + fz * f[4]);
                return out;
            }
            default:
                return null;
        }
    }

    /** Where a shot should look: a fixed point, yourself, or another player by name. */
    static double[] lookTarget(Shot s, float pt) {
        if (s.lookAtPoint != null) return s.lookAtPoint;
        if (s.lookAtEntity == null) return null;
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null) return null;
        net.minecraft.world.entity.Entity e = null;
        if (s.lookAtEntity.equals("@self")) e = mc.player;
        else for (var pl : mc.level.players()) if (pl.getName().getString().equalsIgnoreCase(s.lookAtEntity)) e = pl;
        if (e == null) return null;
        return new double[]{e.xo + (e.getX() - e.xo) * pt, e.yo + (e.getY() - e.yo) * pt + e.getEyeHeight() * 0.85, e.zo + (e.getZ() - e.zo) * pt};
    }

    static void aim(double[] out, double tx, double ty, double tz) {
        double dx = tx - out[0], dy = ty - out[1], dz = tz - out[2];
        double h = Math.sqrt(dx * dx + dz * dz);
        out[3] = Math.toDegrees(Math.atan2(dz, dx)) - 90;
        out[4] = -Math.toDegrees(Math.atan2(dy, h));
    }

    static double catmull(double p0, double p1, double p2, double p3, double t) {
        double t2 = t * t, t3 = t2 * t;
        return 0.5 * (2 * p1 + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2 + (-p0 + 3 * p1 - 3 * p2 + p3) * t3);
    }

    /** Unwraps yaw values so interpolation takes the short way round. */
    static void unwrapYaw(List<double[]> k) {
        for (int i = 1; i < k.size(); i++) {
            double prev = k.get(i - 1)[3];
            double y = k.get(i)[3];
            while (y - prev > 180) y -= 360;
            while (y - prev < -180) y += 360;
            k.get(i)[3] = y;
        }
    }
}
