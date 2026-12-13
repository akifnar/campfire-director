package dev.campfire.director;

import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the shot's camera path as a thin line with a small box on every key, like Replay Mod.
 * Version-specific: 26.x draws with Gizmos during level extraction; 1.21.1 uses RenderType.lines().
 */
public final class PathRenderer {
    static final int LINE = 0xFF3FE6FF, KEY = 0xFFFFFFFF, SELECTED = 0xFFFFB347;

    /** Called at the end of level extraction (mixin on LevelExtractor.extract), where gizmos are collected. */
    public static void draw() {
        {
            if (!DirectorClient.started || !Studio.pathVisibleNow()) return;
            Shot s = Editor.shot;
            if (s.keys.isEmpty()) return;
            for (int i = 0; i < s.keys.size(); i++) {
                Shot.Key k = s.keys.get(i);
                box(k.x, k.y, k.z, 0.25, i == Editor.selected ? SELECTED : KEY);
            }
            if (s.keys.size() < 2) return;
            double[][] pts = Studio.samplePath(s);
            for (int i = 0; i + 1 < pts.length; i++)
                Gizmos.line(new Vec3(pts[i][0], pts[i][1], pts[i][2]), new Vec3(pts[i + 1][0], pts[i + 1][1], pts[i + 1][2]), LINE, 2f);
        }
    }

    /** The 12 edges of a small cube around a key. */
    static void box(double x, double y, double z, double r, int color) {
        double[] a = {x - r, y - r, z - r}, b = {x + r, y + r, z + r};
        double[][] c = new double[8][];
        for (int i = 0; i < 8; i++) c[i] = new double[]{(i & 1) == 0 ? a[0] : b[0], (i & 2) == 0 ? a[1] : b[1], (i & 4) == 0 ? a[2] : b[2]};
        int[][] e = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        for (int[] p : e) Gizmos.line(new Vec3(c[p[0]][0], c[p[0]][1], c[p[0]][2]), new Vec3(c[p[1]][0], c[p[1]][1], c[p[1]][2]), color, 2f);
    }

    private PathRenderer() { }
}
