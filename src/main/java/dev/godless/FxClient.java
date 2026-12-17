package dev.godless;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Client renderer for the custom effects (beams, shockwaves, spheres, light pillars, magic sigils, lightning, flash, shake). */
@Mod.EventBusSubscriber(modid = GodlessMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class FxClient {
    record It(int type, Vec3 a, Vec3 b, int rgb, float size, int life, long start) { }

    static final List<It> ITEMS = new ArrayList<>();
    public static float flash, shake;
    public static int flashRgb = 0xFFFFFF;
    private static final Random RND = new Random();

    public static void add(Net.FxPkt m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        double d = Math.sqrt(mc.player.distanceToSqr(m.x(), m.y(), m.z()));
        if (m.type() == Fx.FLASH) {
            if (d < 96) { flash = Math.max(flash, m.size() * (float) Math.max(0.2, 1 - d / 120)); flashRgb = m.rgb(); }
            return;
        }
        if (m.type() == Fx.SHAKE) { shake = Math.max(shake, m.size() * (float) Math.max(0, 1 - d / 48)); return; }
        if (ITEMS.size() > 160) ITEMS.remove(0);
        ITEMS.add(new It(m.type(), new Vec3(m.x(), m.y(), m.z()), new Vec3(m.x2(), m.y2(), m.z2()), m.rgb(), m.size(), Math.max(1, m.life()), mc.level.getGameTime()));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        flash *= 0.88f;
        shake *= 0.9f;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { ITEMS.clear(); return; }
        long now = mc.level.getGameTime();
        ITEMS.removeIf(i -> now - i.start() > i.life());
    }

    @SubscribeEvent
    public static void camera(ViewportEvent.ComputeCameraAngles e) {
        if (shake > 0.02f) {
            e.setPitch(e.getPitch() + (RND.nextFloat() - 0.5f) * shake * 3f);
            e.setYaw(e.getYaw() + (RND.nextFloat() - 0.5f) * shake * 3f);
            e.setRoll(e.getRoll() + (RND.nextFloat() - 0.5f) * shake * 4f);
        }
    }

    // ------------------------------------------------------------ geometry

    private static void quad(BufferBuilder bb, Matrix4f m, Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4,
                             float r, float g, float b, float a1, float a2, float a3, float a4) {
        bb.vertex(m, (float) p1.x, (float) p1.y, (float) p1.z).color(r, g, b, a1).endVertex();
        bb.vertex(m, (float) p2.x, (float) p2.y, (float) p2.z).color(r, g, b, a2).endVertex();
        bb.vertex(m, (float) p3.x, (float) p3.y, (float) p3.z).color(r, g, b, a3).endVertex();
        bb.vertex(m, (float) p4.x, (float) p4.y, (float) p4.z).color(r, g, b, a4).endVertex();
    }

    /** Camera-facing glowing beam: wide soft bloom + colour body + white-hot core. */
    private static void beam(BufferBuilder bb, Matrix4f m, Vec3 s, Vec3 e, float r, float g, float b, float a, float size) {
        Vec3 dir = e.subtract(s);
        if (dir.lengthSqr() < 1e-6) return;
        dir = dir.normalize();
        Vec3 side = dir.cross(s.add(e).scale(0.5));
        if (side.lengthSqr() < 1e-6) side = dir.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        float[][] layers = {{0.40f, 0f, 0.07f}, {0.22f, 0f, 0.16f}, {0.10f, 0.25f, 0.42f}, {0.04f, 0.9f, 1f}}; // width, mix to white, alpha
        for (float[] l : layers) {
            Vec3 o = side.scale(l[0] * size);
            float rr = r + (1 - r) * l[1], gg = g + (1 - g) * l[1], bl = b + (1 - b) * l[1], al = a * l[2];
            quad(bb, m, s.subtract(o), s.add(o), e.add(o), e.subtract(o), rr, gg, bl, al * 0.3f, al, al, al * 0.3f);
        }
    }

    private static void ring(BufferBuilder bb, Matrix4f m, Vec3 c, double rad, double w, float r, float g, float b, float a) {
        int n = 80;
        double ri = Math.max(0, rad - w);
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            Vec3 p1 = c.add(Math.cos(a0) * ri, 0, Math.sin(a0) * ri), p2 = c.add(Math.cos(a0) * rad, 0, Math.sin(a0) * rad);
            Vec3 p3 = c.add(Math.cos(a1) * rad, 0, Math.sin(a1) * rad), p4 = c.add(Math.cos(a1) * ri, 0, Math.sin(a1) * ri);
            quad(bb, m, p1, p2, p3, p4, r, g, b, a * 0.1f, a, a, a * 0.1f);
        }
    }

    /** Ring standing in the plane perpendicular to n, drawn from two sides so it is visible edge-on too. */
    private static void vring(BufferBuilder bb, Matrix4f m, Vec3 c, Vec3 n, double rad, double w, float r, float g, float b, float a) {
        n = n.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : n.normalize();
        Vec3 u = n.cross(new Vec3(0, 1, 0));
        if (u.lengthSqr() < 1e-6) u = n.cross(new Vec3(1, 0, 0));
        u = u.normalize();
        Vec3 v = n.cross(u).normalize();
        int seg = 72;
        double ri = Math.max(0, rad - w);
        Vec3 t0 = n.scale(w * 0.45);
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
            Vec3 d0 = u.scale(Math.cos(a0)).add(v.scale(Math.sin(a0))), d1 = u.scale(Math.cos(a1)).add(v.scale(Math.sin(a1)));
            Vec3 o0 = c.add(d0.scale(rad)), o1 = c.add(d1.scale(rad)), i0 = c.add(d0.scale(ri)), i1 = c.add(d1.scale(ri));
            quad(bb, m, i0, o0, o1, i1, r, g, b, a * 0.1f, a, a, a * 0.1f);
            quad(bb, m, o0.add(t0), o0.subtract(t0), o1.subtract(t0), o1.add(t0), r, g, b, a * 0.6f, a * 0.6f, a * 0.6f, a * 0.6f);
        }
    }

    private static void sphere(BufferBuilder bb, Matrix4f m, Vec3 c, double rad, float r, float g, float b, float a) {
        int lat = 12, lon = 28;
        for (int i = 0; i < lat; i++) {
            double p0 = Math.PI * i / lat - Math.PI / 2, p1 = Math.PI * (i + 1) / lat - Math.PI / 2;
            for (int j = 0; j < lon; j++) {
                double t0 = Math.PI * 2 * j / lon, t1 = Math.PI * 2 * (j + 1) / lon;
                Vec3 a1 = c.add(rad * Math.cos(p0) * Math.cos(t0), rad * Math.sin(p0), rad * Math.cos(p0) * Math.sin(t0));
                Vec3 a2 = c.add(rad * Math.cos(p0) * Math.cos(t1), rad * Math.sin(p0), rad * Math.cos(p0) * Math.sin(t1));
                Vec3 a3 = c.add(rad * Math.cos(p1) * Math.cos(t1), rad * Math.sin(p1), rad * Math.cos(p1) * Math.sin(t1));
                Vec3 a4 = c.add(rad * Math.cos(p1) * Math.cos(t0), rad * Math.sin(p1), rad * Math.cos(p1) * Math.sin(t0));
                float edge = 0.6f + 0.4f * (float) Math.abs(Math.sin((p0 + p1) / 2)); // brighter toward the poles/rim
                quad(bb, m, a1, a2, a3, a4, r, g, b, a * edge, a * edge, a * edge, a * edge);
            }
        }
    }

    private static void pillar(BufferBuilder bb, Matrix4f m, Vec3 c, double h, double rad, float r, float g, float b, float a) {
        int n = 18;
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            Vec3 b0 = c.add(Math.cos(a0) * rad, 0, Math.sin(a0) * rad), b1 = c.add(Math.cos(a1) * rad, 0, Math.sin(a1) * rad);
            quad(bb, m, b0, b1, b1.add(0, h, 0), b0.add(0, h, 0), r, g, b, a, a, 0f, 0f);
        }
    }

    private static void line(BufferBuilder bb, Matrix4f m, Vec3 p, Vec3 e2, double w, float r, float g, float b, float a) {
        Vec3 d = e2.subtract(p);
        Vec3 perp = new Vec3(-d.z, 0, d.x);
        if (perp.lengthSqr() < 1e-8) return;
        perp = perp.normalize().scale(w);
        quad(bb, m, p.add(perp), p.subtract(perp), e2.subtract(perp), e2.add(perp), r, g, b, a, a, a, a);
    }

    private static void sigil(BufferBuilder bb, Matrix4f m, Vec3 c, double rad, float time, float t, float r, float g, float b, float a) {
        float fa = Math.min(1f, Math.min(t * 8f, (1f - t) * 5f)) * a;
        if (fa <= 0.01f) return;
        ring(bb, m, c, rad, 0.14, r, g, b, fa);
        ring(bb, m, c, rad * 0.86, 0.05, 1f, 1f, 1f, fa * 0.6f);
        ring(bb, m, c, rad * 0.72, 0.07, r, g, b, fa * 0.8f);
        double rot = time * 0.05;
        for (int k = 0; k < 5; k++) {
            double a0 = rot + k * 2 * Math.PI / 5, a1 = rot + ((k + 2) % 5) * 2 * Math.PI / 5;
            line(bb, m, c.add(Math.cos(a0) * rad * 0.7, 0.01, Math.sin(a0) * rad * 0.7),
                    c.add(Math.cos(a1) * rad * 0.7, 0.01, Math.sin(a1) * rad * 0.7), 0.06, r, g, b, fa);
        }
        for (int k = 0; k < 6; k++) {
            double a0 = -rot * 1.4 + k * Math.PI / 3, a1 = -rot * 1.4 + (k + 1) * Math.PI / 3;
            line(bb, m, c.add(Math.cos(a0) * rad * 0.38, 0.01, Math.sin(a0) * rad * 0.38),
                    c.add(Math.cos(a1) * rad * 0.38, 0.01, Math.sin(a1) * rad * 0.38), 0.05, r, g, b, fa * 0.9f);
        }
        for (int k = 0; k < 36; k++) {
            double ang = -rot * 0.6 + k * 2 * Math.PI / 36;
            double in = k % 3 == 0 ? 0.78 : 0.88;
            line(bb, m, c.add(Math.cos(ang) * rad * in, 0.01, Math.sin(ang) * rad * in),
                    c.add(Math.cos(ang) * rad * 0.97, 0.01, Math.sin(ang) * rad * 0.97), 0.045, r, g, b, fa * 0.9f);
        }
    }

    private static void arc(BufferBuilder bb, Matrix4f m, Vec3 s, Vec3 e, float r, float g, float b, float a, float time, long seed) {
        Random rnd = new Random(seed * 31 + (long) (time * 2));
        int n = 14;
        Vec3 prev = s;
        double jag = Math.min(1.2, s.distanceTo(e) * 0.05 + 0.2);
        for (int i = 1; i <= n; i++) {
            Vec3 pt = s.add(e.subtract(s).scale(i / (double) n));
            if (i < n) pt = pt.add((rnd.nextDouble() - 0.5) * jag * 2, (rnd.nextDouble() - 0.5) * jag * 2, (rnd.nextDouble() - 0.5) * jag * 2);
            beam(bb, m, prev, pt, r, g, b, a, 0.5f);
            if (i % 4 == 0) { // side branches
                Vec3 br = pt.add((rnd.nextDouble() - 0.5) * jag * 4, (rnd.nextDouble() - 0.5) * jag * 4, (rnd.nextDouble() - 0.5) * jag * 4);
                beam(bb, m, pt, br, r, g, b, a * 0.6f, 0.3f);
            }
            prev = pt;
        }
    }

    /** Two glowing strands spiralling upward. */
    private static void helix(BufferBuilder bb, Matrix4f m, Vec3 c, double h, double rad, float r, float g, float b, float a, float now, float t) {
        int n = 44;
        double grow = Math.min(1.0, t * 3.0);
        for (int strand = 0; strand < 2; strand++) {
            Vec3 prev = null;
            for (int i = 0; i <= n; i++) {
                double f = i / (double) n * grow;
                double ang = now * 0.3 + f * Math.PI * 6 + strand * Math.PI;
                double rr = rad * (1 - f * 0.45);
                Vec3 pt = c.add(Math.cos(ang) * rr, f * h, Math.sin(ang) * rr);
                if (prev != null) beam(bb, m, prev, pt, r, g, b, a * (1f - (float) f * 0.6f), 0.3f);
                prev = pt;
            }
        }
    }

    /** God rays: beams bursting out in all directions. */
    private static void rays(BufferBuilder bb, Matrix4f m, Vec3 c, double len, float r, float g, float b, float a, float now, float ease) {
        int n = 20;
        double ga = Math.PI * (3 - Math.sqrt(5));
        for (int i = 0; i < n; i++) {
            double y = 1 - (i / (double) (n - 1)) * 2, rr = Math.sqrt(Math.max(0, 1 - y * y)), th = ga * i + now * 0.05;
            Vec3 d = new Vec3(Math.cos(th) * rr, y, Math.sin(th) * rr);
            beam(bb, m, c.add(d.scale(len * 0.12 * ease)), c.add(d.scale(len * ease)), r, g, b, a, 0.55f);
        }
    }

    /** Glowing fissures spreading across the ground. */
    private static void cracks(BufferBuilder bb, Matrix4f m, Vec3 c, double len, float r, float g, float b, float a, long seed, float ease) {
        Random rnd = new Random(seed);
        int n = 12, seg = 8;
        for (int i = 0; i < n; i++) {
            double ang = i * Math.PI * 2 / n + rnd.nextDouble() * 0.4, step = len * ease / seg;
            Vec3 prev = c.add(0, 0.04, 0);
            for (int s = 0; s < seg; s++) {
                ang += (rnd.nextDouble() - 0.5) * 0.7;
                Vec3 nx = prev.add(Math.cos(ang) * step, 0, Math.sin(ang) * step);
                double w = 0.16 * (1 - s / (double) seg);
                line(bb, m, prev, nx, w * 2.0, r, g, b, a * 0.35f);
                line(bb, m, prev, nx, w * 0.6, 1f, 1f, 1f, a * 0.9f);
                prev = nx;
            }
        }
    }

    // ------------------------------------------------------------ render

    public static void render(PoseStack ps, Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (ITEMS.isEmpty() || mc.level == null) return;
        Vec3 cp = cam.getPosition();
        Matrix4f m = ps.last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float now = mc.level.getGameTime() + pt;
        for (It it : ITEMS) {
            float t = (now - it.start()) / it.life();
            if (t < 0 || t > 1) continue;
            float r = ((it.rgb() >> 16) & 255) / 255f, g = ((it.rgb() >> 8) & 255) / 255f, b = (it.rgb() & 255) / 255f;
            Vec3 A = it.a().subtract(cp), B = it.b().subtract(cp);
            float fade = 1f - t * t, ease = 1f - (1f - t) * (1f - t);
            switch (it.type()) {
                case Fx.BEAM -> beam(bb, m, A, B, r, g, b, fade, it.size());
                case Fx.RING -> {
                    ring(bb, m, A.add(0, 0.05, 0), it.size() * ease, 0.5 + it.size() * 0.06, r, g, b, fade);
                    ring(bb, m, A.add(0, 0.06, 0), it.size() * ease * 0.82, 0.18, 1f, 1f, 1f, fade * 0.7f);
                    ring(bb, m, A.add(0, 0.07, 0), it.size() * ease * 0.55, 0.1, r, g, b, fade * 0.5f);
                }
                case Fx.SPHERE -> {
                    sphere(bb, m, A, it.size() * ease, r, g, b, fade * 0.28f);
                    sphere(bb, m, A, it.size() * ease * 0.62, 1f, 1f, 1f, fade * 0.12f);
                }
                case Fx.PILLAR -> {
                    float a = Math.min(1f, t * 6f) * (1f - t);
                    double rad = it.b().x * (1f - t * 0.4f);
                    pillar(bb, m, A, it.size(), rad, r, g, b, a * 0.55f);
                    pillar(bb, m, A, it.size(), rad * 0.4, 1f, 1f, 1f, a * 0.8f);
                }
                case Fx.SIGIL -> sigil(bb, m, A.add(0, 0.04, 0), it.size(), now, t, r, g, b, 0.9f);
                case Fx.ARC -> arc(bb, m, A, B, r, g, b, fade, now, it.start());
                case Fx.HELIX -> helix(bb, m, A, it.size(), it.b().x, r, g, b, fade, now, t);
                case Fx.RAYS -> rays(bb, m, A, it.size(), r, g, b, fade, now, ease);
                case Fx.CRACKS -> cracks(bb, m, A, it.size(), r, g, b, Math.min(1f, (1f - t) * 3f), it.start(), ease);
                case Fx.VRING -> {
                    vring(bb, m, A, it.b(), it.size() * ease, 0.25 + it.size() * 0.04, r, g, b, fade);
                    vring(bb, m, A, it.b(), it.size() * ease * 0.78, 0.08, 1f, 1f, 1f, fade * 0.7f);
                }
                default -> { }
            }
        }
        BufferUploader.drawWithShader(bb.end());
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }
}
