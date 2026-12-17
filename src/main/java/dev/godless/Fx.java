package dev.godless;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

/** Server-side helpers that ask nearby clients to render custom effects (see FxClient). */
public final class Fx {
    public static final int BEAM = 0, RING = 1, SPHERE = 2, PILLAR = 3, SIGIL = 4, ARC = 5, FLASH = 6, SHAKE = 7,
            HELIX = 8, RAYS = 9, CRACKS = 10, VRING = 11;

    public static void send(ServerLevel lv, int type, Vec3 a, Vec3 b, int rgb, float size, int life) {
        Net.CH.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(a.x, a.y, a.z, 96, lv.dimension())),
                new Net.FxPkt(type, a.x, a.y, a.z, b.x, b.y, b.z, rgb, size, life));
    }

    public static void beam(ServerLevel lv, Vec3 a, Vec3 b, int rgb, float size, int life) { send(lv, BEAM, a, b, rgb, size, life); }
    public static void ring(ServerLevel lv, Vec3 c, int rgb, float radius, int life) { send(lv, RING, c, Vec3.ZERO, rgb, radius, life); }
    public static void sphere(ServerLevel lv, Vec3 c, int rgb, float radius, int life) { send(lv, SPHERE, c, Vec3.ZERO, rgb, radius, life); }
    public static void pillar(ServerLevel lv, Vec3 c, int rgb, float height, float radius, int life) { send(lv, PILLAR, c, new Vec3(radius, 0, 0), rgb, height, life); }
    public static void sigil(ServerLevel lv, Vec3 c, int rgb, float radius, int life) { send(lv, SIGIL, c, Vec3.ZERO, rgb, radius, life); }
    public static void arc(ServerLevel lv, Vec3 a, Vec3 b, int rgb, int life) { send(lv, ARC, a, b, rgb, 1f, life); }
    public static void flash(ServerLevel lv, Vec3 c, int rgb, float alpha, int life) { send(lv, FLASH, c, Vec3.ZERO, rgb, alpha, life); }
    public static void helix(ServerLevel lv, Vec3 c, int rgb, float height, float radius, int life) { send(lv, HELIX, c, new Vec3(radius, 0, 0), rgb, height, life); }
    public static void rays(ServerLevel lv, Vec3 c, int rgb, float len, int life) { send(lv, RAYS, c, Vec3.ZERO, rgb, len, life); }
    public static void cracks(ServerLevel lv, Vec3 c, int rgb, float len, int life) { send(lv, CRACKS, c, Vec3.ZERO, rgb, len, life); }
    /** Ring standing in the plane perpendicular to normal. */
    public static void vring(ServerLevel lv, Vec3 c, Vec3 normal, int rgb, float radius, int life) { send(lv, VRING, c, normal, rgb, radius, life); }
    public static void shake(ServerLevel lv, Vec3 c, float amp, int life) { send(lv, SHAKE, c, Vec3.ZERO, 0xFFFFFF, amp, life); }
}
