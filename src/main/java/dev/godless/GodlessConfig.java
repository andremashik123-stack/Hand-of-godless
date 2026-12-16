package dev.godless;

import net.minecraftforge.common.ForgeConfigSpec;
import java.util.List;

public final class GodlessConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue UNLOCK_LEVELS, MAX_ENERGY;
    public static final ForgeConfigSpec.DoubleValue REGEN;
    public static final ForgeConfigSpec.BooleanValue MODIFY_WORLD, ALLOW_ON_PLAYERS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> DISABLED;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        UNLOCK_LEVELS = b.comment("XP levels to unlock a power in survival").defineInRange("unlockLevels", 30, 0, 1000);
        MAX_ENERGY = b.defineInRange("maxEnergy", 1000, 10, 100000);
        REGEN = b.comment("Energy regenerated per tick").defineInRange("energyRegenPerTick", 0.5, 0.0, 1000.0);
        MODIFY_WORLD = b.comment("Allow powers to break/place blocks and explode").define("powersModifyWorld", true);
        ALLOW_ON_PLAYERS = b.comment("Allow offensive powers on other players (PvP)").define("allowPowersOnPlayers", true);
        DISABLED = b.comment("Power ids to disable, e.g. [\"apocalypse\", \"void\"]")
                .<String>defineList("disabledPowers", List.<String>of(), o -> o instanceof String);
        SPEC = b.build();
    }
}
