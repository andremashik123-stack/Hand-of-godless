package dev.godless;

import net.minecraft.network.chat.Component;

public enum Power {
    CELESTIAL, TIME, REALITY, MATTER, TELEKINESIS, SUPERSPEED, HEAT, VOID, ELECTRO, SONIC, CHAINS,
    GRAVITY, PHASE, RIFT, WEATHER, TERRA, CRYO, MIND, CLONES, LIFE, OMNI, SCALE, APOCALYPSE,
    PRISON, SHACKLES;

    public String id() { return name().toLowerCase(); }
    public Component title() { return Component.translatable("power.godless." + id()); }
    public Component hint() { return Component.translatable("power.godless." + id() + ".hint"); }
}
