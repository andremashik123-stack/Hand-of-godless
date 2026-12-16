package dev.godless;

import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;

@Mod(GodlessMod.MODID)
public class GodlessMod {
    public static final String MODID = "godless";

    public GodlessMod() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, GodlessConfig.SPEC);
        Net.register();
    }
}
