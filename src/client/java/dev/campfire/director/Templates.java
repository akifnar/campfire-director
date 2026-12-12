package dev.campfire.director;

import java.util.List;

/**
 * Ready-made camera moves around a subject. Pure math: the caller passes the subject position and
 * the direction the viewer is coming from, and gets back a Shot that looks at the subject.
 */
public final class Templates {
    public static final List<String> NAMES = List.of("drone", "pushin", "flyby", "crane", "dolly", "orbit", "topdown");

    public static String label(String name) {
        return switch (name) {
            case "drone" -> "Drone reveal";
            case "pushin" -> "Push in";
            case "flyby" -> "Flyby";
            case "crane" -> "Crane up";
            case "dolly" -> "Dolly zoom";
            case "orbit" -> "Orbit";
            case "topdown" -> "Top down";
            default -> name;
        };
    }

    public static String describe(String name) {
        return switch (name) {
            case "drone" -> "Drone reveal: rises and pulls back from the subject";
            case "pushin" -> "Push in: slowly moves from far away towards the subject";
            case "flyby" -> "Flyby: sweeps past the subject from side to side";
            case "crane" -> "Crane: lifts straight up while watching the subject";
            case "dolly" -> "Dolly zoom: pulls back while zooming in (the Vertigo effect)";
            case "orbit" -> "Orbit: circles the subject once";
            case "topdown" -> "Top down: drops from high above towards the subject";
            default -> "";
        };
    }

    /**
     * @param t     subject position x, y, z
     * @param from  a point on the viewer's side (usually where you stand); sets which side the shot starts on
     * @param secs  length in seconds
     * @param scale distance multiplier (1 = framed for a player or a house, 3 = a big build)
     */
    public static Shot make(String name, double[] t, double[] from, double secs, double scale) {
        double dx = from[0] - t[0], dz = from[2] - t[2];
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1e-3) { dx = 0; dz = -1; len = 1; }
        double bx = dx / len, bz = dz / len;   // from the subject towards the viewer
        double sx = -bz, sz = bx;              // sideways
        double s = Math.max(0.2, scale);
        Shot shot = new Shot();
        shot.name = name;
        shot.lookAtPoint = t.clone();
        switch (name) {
            case "drone" -> {
                key(shot, t, 0, bx * 6 * s, 2 * s, bz * 6 * s);
                key(shot, t, 1, bx * 30 * s, 24 * s, bz * 30 * s);
            }
            case "pushin" -> {
                key(shot, t, 0, bx * 32 * s, 9 * s, bz * 32 * s);
                key(shot, t, 1, bx * 7 * s, 2 * s, bz * 7 * s);
            }
            case "flyby" -> {
                key(shot, t, 0, (bx * 9 - sx * 28) * s, 3 * s, (bz * 9 - sz * 28) * s);
                key(shot, t, 0.5, bx * 9 * s, 3 * s, bz * 9 * s);
                key(shot, t, 1, (bx * 9 + sx * 28) * s, 3 * s, (bz * 9 + sz * 28) * s);
                shot.smoothEnds = false;
            }
            case "crane" -> {
                key(shot, t, 0, bx * 12 * s, 0.5 * s, bz * 12 * s);
                key(shot, t, 1, bx * 12 * s, 20 * s, bz * 12 * s);
            }
            case "dolly" -> {
                // keep the subject the same size: tan(fov/2) * distance stays constant
                double near = 7 * s, far = 26 * s, fovNear = 75;
                double fovFar = Math.toDegrees(2 * Math.atan(Math.tan(Math.toRadians(fovNear / 2)) * near / far));
                key(shot, t, 0, bx * near, 1.5 * s, bz * near).fov = fovNear;
                key(shot, t, 1, bx * far, 1.5 * s, bz * far).fov = fovFar;
            }
            case "orbit" -> {
                double r = 14 * s, h = 6 * s, a0 = Math.atan2(bz, bx);
                int n = 12;
                for (int i = 0; i <= n; i++) {
                    double a = a0 + 2 * Math.PI * i / n;
                    key(shot, t, (double) i / n, Math.cos(a) * r, h, Math.sin(a) * r);
                }
                shot.smoothEnds = false;
            }
            case "topdown" -> {
                key(shot, t, 0, bx * 2 * s, 45 * s, bz * 2 * s);
                key(shot, t, 1, bx * 4 * s, 10 * s, bz * 4 * s);
            }
            default -> throw new IllegalArgumentException("unknown template '" + name + "', try: " + String.join(", ", NAMES));
        }
        for (Shot.Key k : shot.keys) k.t *= secs;
        shot.normalize();
        return shot;
    }

    /** Adds a key at offset (ox, oy, oz) from the subject, aimed at it. u is 0..1 of the shot length. */
    private static Shot.Key key(Shot shot, double[] t, double u, double ox, double oy, double oz) {
        double[] p = {t[0] + ox, t[1] + oy, t[2] + oz, 0, 0};
        Director.aim(p, t[0], t[1], t[2]);
        Shot.Key k = new Shot.Key(u, p[0], p[1], p[2], p[3], p[4]);
        shot.keys.add(k);
        return k;
    }

    private Templates() { }
}
