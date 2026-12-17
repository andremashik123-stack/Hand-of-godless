package dev.godless;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** A unique visual signature for every power, played whenever one of its abilities is cast. */
public final class FxPresets {
    public static void cast(ServerLevel lv, Power pw, Vec3 c, float s) {
        int col = PowerStyle.color(pw.ordinal());
        Vec3 g = c.add(0, 0.05, 0), body = c.add(0, 1, 0);
        Vec3 X = new Vec3(1, 0, 0), Z = new Vec3(0, 0, 1), Y = new Vec3(0, 1, 0);
        Fx.sigil(lv, g, col, 2.4f * s, 24);
        switch (pw) {
            case CELESTIAL -> { Fx.rays(lv, body, 0xFFE9A0, 9 * s, 22); Fx.helix(lv, g, col, 7 * s, 1.6f, 30); Fx.pillar(lv, g, col, 14 * s, 1.1f, 26); }
            case TIME -> { Fx.vring(lv, body, X, col, 1.6f * s, 30); Fx.vring(lv, body, Z, 0xFFFFFF, 2.2f * s, 36); Fx.helix(lv, g, col, 4 * s, 1.2f, 28); }
            case REALITY -> { Fx.cracks(lv, g, col, 7 * s, 26); Fx.rays(lv, body, 0xFFFFFF, 6 * s, 18); Fx.sphere(lv, body, col, 3 * s, 16); }
            case MATTER -> { Fx.sphere(lv, body, col, 2.6f * s, 14); Fx.ring(lv, g, 0xFFFFFF, 3.5f * s, 16); Fx.pillar(lv, g, col, 6 * s, 0.8f, 18); }
            case TELEKINESIS -> { Fx.vring(lv, body, X, col, 1.5f * s, 24); Fx.vring(lv, body, Z, col, 1.9f * s, 28); Fx.arc(lv, body, body.add(0, 2.5 * s, 0), 0xFFFFFF, 10); }
            case SUPERSPEED -> { Fx.beam(lv, body.add(-3, 0, 0), body.add(3, 0, 0), col, 0.8f, 8); Fx.beam(lv, body.add(0, 0, -3), body.add(0, 0, 3), 0xFFFFFF, 0.6f, 8); Fx.ring(lv, g, col, 4 * s, 14); }
            case HEAT -> { Fx.rays(lv, body, col, 7 * s, 18); Fx.helix(lv, g, 0xFFAA33, 5 * s, 1.1f, 26); Fx.ring(lv, g, col, 4 * s, 16); }
            case VOID -> { Fx.sphere(lv, body, 0x3A1C6B, 3 * s, 20); Fx.vring(lv, body, X, col, 2.2f * s, 26); Fx.cracks(lv, g, col, 5 * s, 24); }
            case ELECTRO -> { for (int i = 0; i < 3; i++) Fx.arc(lv, body, body.add(Math.cos(i * 2.1) * 4 * s, 1.5, Math.sin(i * 2.1) * 4 * s), col, 8); Fx.rays(lv, body, 0xFFFFFF, 5 * s, 12); }
            case SONIC -> { Fx.vring(lv, body, Y, 0xFFFFFF, 2.5f * s, 18); Fx.vring(lv, body, X, col, 3.5f * s, 22); Fx.ring(lv, g, col, 5 * s, 18); }
            case CHAINS -> { Fx.helix(lv, g, col, 6 * s, 1.4f, 30); Fx.cracks(lv, g, 0xFF3B1F, 6 * s, 26); Fx.pillar(lv, g, col, 10 * s, 1f, 22); }
            case GRAVITY -> { Fx.vring(lv, body, X, col, 2f * s, 26); Fx.vring(lv, body, Z, col, 2.8f * s, 30); Fx.sphere(lv, body, col, 2 * s, 18); }
            case PHASE -> { Fx.helix(lv, g, col, 4 * s, 1.2f, 26); Fx.sphere(lv, body, col, 2.4f * s, 16); }
            case RIFT -> { Fx.vring(lv, body, Z, col, 1.8f * s, 28); Fx.vring(lv, body, Z, 0xFFFFFF, 1.2f * s, 22); Fx.rays(lv, body, col, 5 * s, 16); }
            case WEATHER -> { Fx.pillar(lv, g, 0xB8C8E0, 16 * s, 2f, 28); Fx.arc(lv, body.add(0, 12, 0), body, 0xFFFFFF, 10); Fx.helix(lv, g, col, 8 * s, 2f, 30); }
            case TERRA -> { Fx.cracks(lv, g, 0xC48A4A, 8 * s, 30); Fx.ring(lv, g, col, 5 * s, 18); Fx.pillar(lv, g, col, 5 * s, 1.4f, 18); }
            case CRYO -> { Fx.rays(lv, body, 0xDDF6FF, 7 * s, 20); Fx.helix(lv, g, col, 6 * s, 1.3f, 28); Fx.sphere(lv, body, col, 2.8f * s, 18); }
            case MIND -> { Fx.vring(lv, body.add(0, 0.8, 0), Y, col, 1.3f * s, 26); Fx.vring(lv, body.add(0, 0.8, 0), X, 0xFFFFFF, 1.7f * s, 28); Fx.helix(lv, g, col, 4 * s, 1f, 26); }
            case CLONES -> { for (int i = 0; i < 3; i++) Fx.pillar(lv, g.add(Math.cos(i * 2.09) * 2.5, 0, Math.sin(i * 2.09) * 2.5), col, 7 * s, 0.6f, 22); }
            case LIFE -> { Fx.helix(lv, g, col, 6 * s, 1.5f, 30); Fx.pillar(lv, g, 0xFFFFFF, 12 * s, 0.7f, 26); Fx.rays(lv, body, col, 5 * s, 18); }
            case OMNI -> { Fx.ring(lv, g, col, 6 * s, 20); Fx.ring(lv, g, 0xFFFFFF, 9 * s, 26); Fx.rays(lv, body, col, 8 * s, 20); }
            case SCALE -> { Fx.vring(lv, body, Y, col, 2f * s, 22); Fx.sphere(lv, body, col, 2.4f * s, 16); }
            case APOCALYPSE -> { Fx.cracks(lv, g, 0xFF3B1F, 10 * s, 36); Fx.rays(lv, body, 0xFFAA33, 10 * s, 24); Fx.pillar(lv, g, col, 22 * s, 1.6f, 28); }
            case PRISON -> { Fx.vring(lv, body, X, 0xE0E0E0, 2f * s, 26); Fx.pillar(lv, g, col, 8 * s, 1f, 22); }
            case SHACKLES -> { Fx.helix(lv, g, col, 5 * s, 1.5f, 28); Fx.vring(lv, body, Y, col, 1.8f * s, 24); Fx.vring(lv, body, Y, 0xFFFFFF, 2.4f * s, 30); Fx.rays(lv, body, col, 5 * s, 16); }
            default -> { }
        }
    }
}
