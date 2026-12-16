package dev.godless;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.network.PacketDistributor;

/** All per-player state lives in persistent data (kept after death via the Clone event). */
public final class PowerData {
    public static CompoundTag tag(Player p) {
        CompoundTag root = p.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        CompoundTag persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains("godless")) persisted.put("godless", new CompoundTag());
        return persisted.getCompound("godless");
    }

    public static boolean isOp(Player p) { return tag(p).getBoolean("op"); }
    public static boolean free(Player p) { return p.isCreative() || isOp(p); }

    public static boolean unlocked(Player p, Power pw) {
        return p.isCreative() || p.isSpectator() || isOp(p) || (tag(p).getInt("mask") & (1 << pw.ordinal())) != 0;
    }

    public static int mask(Player p) {
        return (p.isCreative() || p.isSpectator() || isOp(p)) ? (1 << Power.values().length) - 1 : tag(p).getInt("mask");
    }

    public static void unlock(Player p, Power pw) {
        CompoundTag t = tag(p);
        t.putInt("mask", t.getInt("mask") | (1 << pw.ordinal()));
    }

    public static Power selected(Player p) {
        CompoundTag t = tag(p);
        int i = t.contains("sel") ? t.getInt("sel") : -1;
        return (i < 0 || i >= Power.values().length) ? null : Power.values()[i];
    }

    public static float energy(Player p) {
        CompoundTag t = tag(p);
        return t.contains("en") ? t.getFloat("en") : GodlessConfig.MAX_ENERGY.get();
    }

    public static void setEnergy(Player p, float v) { tag(p).putFloat("en", v); }

    public static void sync(ServerPlayer p) {
        Power s = selected(p);
        Net.CH.send(PacketDistributor.PLAYER.with(() -> p),
                new Net.Sync(mask(p), s == null ? -1 : s.ordinal(), isOp(p) ? GodlessConfig.MAX_ENERGY.get() : energy(p),
                        GodlessConfig.MAX_ENERGY.get(), isOp(p)));
    }
}
