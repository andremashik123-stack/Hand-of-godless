package dev.godless;

import net.minecraft.world.entity.player.Player;

public final class ScaleState {
    public static float get(Player p) {
        if (p.level() == null) return 1f;
        if (p.level().isClientSide) return ClientState.SCALES.getOrDefault(p.getUUID(), 1f);
        net.minecraft.nbt.CompoundTag t = PowerData.tag(p);
        return t.contains("scale") ? t.getFloat("scale") : 1f;
    }
}
