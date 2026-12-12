package dev.campfire.director;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the shot's camera path as a thin line with a small box on every key, like Replay Mod.
 * Version-specific: 1.21.1 draws with RenderType.lines(); 26.x uses Gizmos.
 */
final class PathRenderer {
    static void register() {
        WorldRenderEvents.AFTER_TRANSLUCENT.register(ctx -> {
            if (!Studio.pathVisibleNow()) return;
            Shot s = Editor.shot;
            if (s.keys.isEmpty() || ctx.consumers() == null) return;
            Vec3 cam = ctx.camera().getPosition();
            PoseStack ps = ctx.matrixStack();
            ps.pushPose();
            ps.translate(-cam.x, -cam.y, -cam.z);
            VertexConsumer vc = ctx.consumers().getBuffer(RenderType.lines());
            PoseStack.Pose pose = ps.last();
            int sel = Editor.selected;
            for (int i = 0; i < s.keys.size(); i++) {
                Shot.Key k = s.keys.get(i);
                double r = 0.25;
                float g = i == sel ? 0.7f : 1f, b = i == sel ? 0.28f : 1f;
                LevelRenderer.renderLineBox(ps, vc, new AABB(k.x - r, k.y - r, k.z - r, k.x + r, k.y + r, k.z + r), 1f, g, b, 1f);
            }
            if (s.keys.size() >= 2) {
                double[][] pts = Studio.samplePath(s);
                for (int i = 0; i + 1 < pts.length; i++) {
                    double[] a = pts[i], c = pts[i + 1];
                    float nx = (float) (c[0] - a[0]), ny = (float) (c[1] - a[1]), nz = (float) (c[2] - a[2]);
                    float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                    if (len < 1e-4) continue;
                    nx /= len; ny /= len; nz /= len;
                    vc.addVertex(pose, (float) a[0], (float) a[1], (float) a[2]).setColor(0.25f, 0.9f, 1f, 1f).setNormal(pose, nx, ny, nz);
                    vc.addVertex(pose, (float) c[0], (float) c[1], (float) c[2]).setColor(0.25f, 0.9f, 1f, 1f).setNormal(pose, nx, ny, nz);
                }
            }
            ps.popPose();
        });
    }

    private PathRenderer() { }
}
