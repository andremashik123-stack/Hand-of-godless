package dev.godless;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.Random;

public final class ClientSetup {
    static final String CAT = "key.categories.godless";
    static final KeyMapping A = new KeyMapping("key.godless.a", GLFW.GLFW_KEY_R, CAT);
    static final KeyMapping B = new KeyMapping("key.godless.b", GLFW.GLFW_KEY_G, CAT);
    static final KeyMapping C = new KeyMapping("key.godless.c", GLFW.GLFW_KEY_H, CAT);
    static final KeyMapping WHEEL = new KeyMapping("key.godless.wheel", InputConstants.Type.MOUSE,
            GLFW.GLFW_MOUSE_BUTTON_MIDDLE, CAT);
    static final boolean[] last = new boolean[3];
    static final int[] hold = new int[3];
    static float fov = 1f;
    private static final String[] ROMAN = {"I", "II", "III"};

    // ------------------------------------------------------------ screen effects

    static void vignette(GuiGraphics g, int w, int h, int rgb, int maxA, float sizeFrac) {
        int size = (int) (Math.min(w, h) * sizeFrac);
        for (int i = 0; i < size; i += 2) {
            float k = 1f - i / (float) size;
            int a = (int) (maxA * k * k);
            if (a <= 0) continue;
            int c = ((a & 0xFF) << 24) | rgb;
            g.fill(i, i, w - i, i + 2, c);
            g.fill(i, h - i - 2, w - i, h - i, c);
            g.fill(i, i + 2, i + 2, h - i - 2, c);
            g.fill(w - i - 2, i + 2, w - i, h - i - 2, c);
        }
    }

    static void speedLines(GuiGraphics g, int w, int h, float time, int alpha) {
        Random r = new Random((long) (time * 3));
        for (int k = 0; k < 26; k++) {
            int len = 30 + r.nextInt(90);
            if (r.nextBoolean()) { // vertical streaks near top/bottom
                int x = r.nextInt(w), y = r.nextBoolean() ? r.nextInt(h / 4) : h - h / 4 + r.nextInt(h / 4) - len;
                g.fill(x, y, x + 1, y + len, (alpha << 24) | 0xFFFFFF);
            } else {   // horizontal streaks near left/right
                int y = r.nextInt(h), x = r.nextBoolean() ? r.nextInt(w / 5) : w - w / 5 + r.nextInt(w / 5) - len;
                g.fill(x, y, x + len, y + 1, (alpha << 24) | 0xFFFFFF);
            }
        }
    }

    static void fx(GuiGraphics g, int w, int h, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float time = mc.level.getGameTime() + pt;
        int sel = ClientState.sel;
        boolean heat = sel == Power.HEAT.ordinal() && last[0];
        boolean speed = sel == Power.SUPERSPEED.ordinal() && last[0];
        boolean sonic = sel == Power.SONIC.ordinal() && last[0];
        boolean tm = sel == Power.TIME.ordinal() && last[0];
        boolean grav = sel == Power.GRAVITY.ordinal() && last[0];
        if (heat) vignette(g, w, h, 0xFF2200, 110 + (int) (25 * Math.sin(time * 0.5)), 0.35f);
        if (speed) { vignette(g, w, h, 0x40C8FF, 90, 0.3f); speedLines(g, w, h, time, 110); }
        if (sonic) { boolean boom = hold[0] > 40; vignette(g, w, h, 0xFFFFFF, boom ? 150 : 50, 0.35f); if (boom) speedLines(g, w, h, time, 170); }
        if (tm) { g.fill(0, 0, w, h, 0x28FFD060); vignette(g, w, h, 0xFFB000, 100, 0.3f); }
        if (grav) vignette(g, w, h, 0x6A2CA8, 100, 0.35f);
        if (ClientState.phase) vignette(g, w, h, 0x9A5CFF, 80 + (int) (30 * Math.sin(time * 0.15)), 0.4f);
        if (ClientState.cel != 0) vignette(g, w, h, ClientState.cel == 1 ? 0xFFB020 : 0x8AB4FF, 80, 0.3f);
        if (ClientState.omniTicks > 0) vignette(g, w, h, 0x00E5FF, 45, 0.25f);
        if (ClientState.imm) vignette(g, w, h, 0xFFD24A, 70 + (int) (30 * Math.sin(time * 0.2)), 0.3f);
        if (FxClient.flash > 0.01f) g.fill(0, 0, w, h, (((int) (Math.min(1f, FxClient.flash) * 255)) << 24) | FxClient.flashRgb);
    }

    /** Author watermark in the corner. */
    static void watermark(Font font, GuiGraphics g, int w, int h, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui && mc.screen == null) return;
        String s = "TG:@AstraKwka";
        int tw = font.width(s), x = w - tw - 8, y = h - 14;
        float time = (mc.level != null ? mc.level.getGameTime() : 0) + pt;
        g.fill(x - 5, y - 3, x + tw + 4, y + 11, 0x99000000);
        g.fill(x - 5, y - 3, x - 3, y + 11, 0xFFFFC83C);
        g.renderOutline(x - 5, y - 3, tw + 9, 14, 0x55FFC83C);
        int c = 0xFF000000 | brighten(0xFFC83C, 0.85f + 0.15f * (float) Math.sin(time * 0.08));
        g.drawString(font, s, x, y, c, true);
    }

    // ------------------------------------------------------------ HUD

    static void hud(Font font, GuiGraphics g, int w, int h, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || ClientState.sel < 0 || mc.player == null) return;
        int i = ClientState.sel;
        Power pw = Power.values()[i];
        int rgb = PowerStyle.color(i), col = 0xFF000000 | rgb;
        int rank = Math.min(3, (int) ((ClientState.ranks >> (2 * i)) & 3) + 1);
        int pwid = 160, x = w / 2 - pwid / 2, y = h - 88;
        g.fill(x, y, x + pwid, y + 36, 0xAA0A0A12);
        g.fill(x, y, x + 3, y + 36, col);
        g.renderOutline(x, y, pwid, 36, 0x66000000 | rgb);
        g.renderItem(PowerStyle.icon(i), x + 8, y + 9);
        g.drawString(font, pw.title().copy().append(" " + ROMAN[rank - 1]), x + 30, y + 4, 0xFFFFFFFF, true);

        float frac = Math.max(0f, Math.min(1f, ClientState.energy / Math.max(1f, ClientState.max)));
        int bx = x + 30, by = y + 16, bw = pwid - 36, bh = 6;
        g.fill(bx - 1, by - 1, bx + bw + 1, by + bh + 1, 0xFF0A0A0A);
        int fw = (int) (bw * frac);
        boolean low = frac < 0.15f && (mc.level.getGameTime() / 5) % 2 == 0;
        int top = low ? 0xFFFF5555 : 0xFF000000 | brighten(rgb, 1.25f), bot = low ? 0xFFAA0000 : 0xFF000000 | brighten(rgb, 0.6f);
        if (fw > 0) g.fillGradient(bx, by, bx + fw, by + bh, top, bot);

        String[] keys = {"R", "G", "H"};
        for (int k = 0; k < 3; k++) {
            int kx = bx + k * 18, ky = y + 25;
            g.fill(kx, ky, kx + 15, ky + 9, last[k] ? col : 0xAA222233);
            g.drawString(font, keys[k], kx + 5, ky + 1, last[k] ? 0xFF000000 : 0xFFCCCCCC, false);
        }
        String txt = (int) ClientState.energy + "/" + (int) ClientState.max;
        g.drawString(font, txt, x + pwid - 4 - font.width(txt), y + 26, 0xFF9FE8FF, false);
        if (ClientState.imm) g.drawCenteredString(font, Component.translatable("gui.godless.immortal"), w / 2, y - 12, 0xFFFFD24A);
    }

    static int brighten(int rgb, float f) {
        int r = Math.min(255, (int) (((rgb >> 16) & 255) * f)), gg = Math.min(255, (int) (((rgb >> 8) & 255) * f)), b = Math.min(255, (int) ((rgb & 255) * f));
        return (r << 16) | (gg << 8) | b;
    }

    @Mod.EventBusSubscriber(modid = GodlessMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) {
            e.register(A); e.register(B); e.register(C); e.register(WHEEL);
        }

        @SubscribeEvent
        public static void overlays(RegisterGuiOverlaysEvent e) {
            e.registerAboveAll("godless_fx", (gui, g, pt, w, h) -> fx(g, w, h, pt));
            e.registerAboveAll("godless_hud", (gui, g, pt, w, h) -> hud(gui.getFont(), g, w, h, pt));
            e.registerAboveAll("godless_wm", (gui, g, pt, w, h) -> watermark(gui.getFont(), g, w, h, pt));
        }
    }

    @Mod.EventBusSubscriber(modid = GodlessMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeBus {
        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            KeyMapping[] ks = {A, B, C};
            for (int i = 0; i < 3; i++) {
                boolean d = mc.screen == null && ks[i].isDown();
                if (d != last[i]) { last[i] = d; ClientHooks.send(new Net.Action(0, i, d)); }
                hold[i] = last[i] ? hold[i] + 1 : 0;
            }
            while (WHEEL.consumeClick()) if (mc.screen == null) mc.setScreen(new PowerScreen());

            int sel = ClientState.sel;
            float target = 1f;
            if (sel == Power.SUPERSPEED.ordinal() && last[0]) target = 1.22f;
            else if (sel == Power.SONIC.ordinal() && last[0]) target = hold[0] > 40 ? 1.6f : 1.12f;
            else if (sel == Power.HEAT.ordinal() && last[0]) target = 0.93f;
            else if (sel == Power.TIME.ordinal() && last[0]) target = 1.06f;
            else if (ClientState.phase) target = 1.05f;
            fov += (target - fov) * 0.18f;
        }

        @SubscribeEvent
        public static void fov(ComputeFovModifierEvent e) {
            e.setNewFovModifier(e.getNewFovModifier() * fov);
        }
    }
}
