package de.texturemixer.killfx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import de.texturemixer.MixerConfig;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Crystal Glow: weicher, zur Kamera gedrehter Schein (Bloom) um jeden End Crystal. Mehrere Ringe mit weichem Auslaufen,
 * heller Kern, leichtes Pulsieren. Stärke und Farbe stehen in der Config.
 */
public final class CrystalGlow {
    private CrystalGlow() {}

    private static final int SEGMENTS = 28;
    private static final int RINGS = 7;
    private static final double MAX_DISTANCE = 96;

    public static void render(LevelRenderContext ctx) {
        MixerConfig c = MixerConfig.get();
        if (!c.crystalGlowOn) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 cam = ctx.levelState().cameraRenderState.pos;
        Quaternionf q = ctx.levelState().cameraRenderState.orientation;
        Vector3f right = new Vector3f(1, 0, 0).rotate(q);
        Vector3f up = new Vector3f(0, 1, 0).rotate(q);
        final float strength = Math.max(0.1f, Math.min(1f, c.crystalGlowStrength));
        final int rgb = c.crystalGlowColor & 0xFFFFFF;
        double now = System.currentTimeMillis() / 1000.0;

        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof EndCrystal)) continue;
            Vec3 center = e.position().add(0, 1.25 + 0.08 * Math.sin(now * 2.0 + e.getId()), 0).subtract(cam);
            if (center.lengthSqr() > MAX_DISTANCE * MAX_DISTANCE) continue;
            float pulse = 0.92f + 0.08f * (float) Math.sin(now * 3.1 + e.getId() * 1.7);
            final Vec3 cc = center;
            final float pl = pulse;
            ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), RenderTypes.lightning(),
                    (pose, buf) -> disc(buf, pose.pose(), cc, right, up, 0.55f + 1.35f * strength, strength * pl, rgb));
        }
    }

    private static void disc(VertexConsumer buf, Matrix4f m, Vec3 c, Vector3f right, Vector3f up,
                             float radius, float strength, int rgb) {
        for (int ring = 0; ring < RINGS; ring++) {
            float r0 = radius * ring / RINGS, r1 = radius * (ring + 1) / RINGS;
            float a0 = falloff(ring / (float) RINGS, strength);
            float a1 = falloff((ring + 1) / (float) RINGS, strength);
            // Kern heller: zur Mitte hin Richtung Weiß
            int c0 = whiten(rgb, 1f - ring / (float) RINGS);
            int c1 = whiten(rgb, 1f - (ring + 1) / (float) RINGS);
            for (int i = 0; i < SEGMENTS; i++) {
                double t0 = Math.PI * 2 * i / SEGMENTS, t1 = Math.PI * 2 * (i + 1) / SEGMENTS;
                Vec3 p00 = at(c, right, up, r0, t0), p01 = at(c, right, up, r0, t1);
                Vec3 p10 = at(c, right, up, r1, t0), p11 = at(c, right, up, r1, t1);
                vertex(buf, m, p00, c0, a0);
                vertex(buf, m, p10, c1, a1);
                vertex(buf, m, p11, c1, a1);
                vertex(buf, m, p01, c0, a0);
                vertex(buf, m, p01, c0, a0);
                vertex(buf, m, p11, c1, a1);
                vertex(buf, m, p10, c1, a1);
                vertex(buf, m, p00, c0, a0);
            }
        }
    }

    private static float falloff(float x, float strength) {
        float k = 1f - x;
        return Math.max(0f, Math.min(1f, k * k * k * 0.9f * strength + (x < 0.2f ? 0.25f * strength * (1f - x / 0.2f) : 0f)));
    }

    private static int whiten(int rgb, float f) {
        f = Math.max(0f, Math.min(1f, f)) * 0.55f;
        int r = (int) (((rgb >> 16) & 255) + (255 - ((rgb >> 16) & 255)) * f);
        int g = (int) (((rgb >> 8) & 255) + (255 - ((rgb >> 8) & 255)) * f);
        int b = (int) ((rgb & 255) + (255 - (rgb & 255)) * f);
        return (r << 16) | (g << 8) | b;
    }

    private static Vec3 at(Vec3 c, Vector3f right, Vector3f up, float r, double a) {
        double x = Math.cos(a) * r, y = Math.sin(a) * r;
        return new Vec3(c.x + right.x * x + up.x * y, c.y + right.y * x + up.y * y, c.z + right.z * x + up.z * y);
    }

    private static void vertex(VertexConsumer buf, Matrix4f m, Vec3 p, int rgb, float alpha) {
        buf.addVertex(m, (float) p.x, (float) p.y, (float) p.z)
                .setColor((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, (int) (Math.max(0, Math.min(1, alpha)) * 255));
    }
}
