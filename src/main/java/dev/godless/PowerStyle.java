package dev.godless;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/** Icon (an item) and accent colour for each power, in Power enum order. */
public final class PowerStyle {
    private static final String[] ITEMS = {"sunflower", "clock", "ender_eye", "gunpowder", "redstone", "sugar", "blaze_powder",
            "ender_pearl", "lightning_rod", "elytra", "chain", "obsidian", "glass", "ender_chest", "water_bucket", "dirt",
            "blue_ice", "amethyst_shard", "armor_stand", "golden_apple", "spyglass", "red_mushroom", "fire_charge", "iron_bars", "lead"};
    private static final int[] COLORS = {0xFFC83C, 0xF2D16B, 0xB36BFF, 0xB0B0B0, 0xFF3355, 0x4DD0FF, 0xFF3B1F, 0x7A3CFF,
            0x7DF9FF, 0xE0F7FF, 0xFF7A1A, 0x8B4CC9, 0x8CFFC8, 0xC06BFF, 0x6FA8FF, 0xC48A4A, 0xA8E8FF, 0xFF6BD6, 0x8892A6,
            0x59E36B, 0xFFE066, 0xFF9F43, 0xFF4500, 0xC8C8C8, 0xFFD24A};
    private static final ItemStack[] CACHE = new ItemStack[ITEMS.length];

    public static ItemStack icon(int i) {
        if (CACHE[i] == null) {
            Item it = ForgeRegistries.ITEMS.getValue(new ResourceLocation("minecraft", ITEMS[i]));
            CACHE[i] = new ItemStack(it == null ? net.minecraft.world.item.Items.BARRIER : it);
        }
        return CACHE[i];
    }

    public static int color(int i) { return COLORS[Math.max(0, Math.min(COLORS.length - 1, i))]; }
}
