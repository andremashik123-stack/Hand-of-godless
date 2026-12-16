package dev.godless;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

public final class ClientSetup {
    static final String CAT = "key.categories.godless";
    static final KeyMapping A = new KeyMapping("key.godless.a", GLFW.GLFW_KEY_R, CAT);
    static final KeyMapping B = new KeyMapping("key.godless.b", GLFW.GLFW_KEY_G, CAT);
    static final KeyMapping C = new KeyMapping("key.godless.c", GLFW.GLFW_KEY_H, CAT);
    static final KeyMapping WHEEL = new KeyMapping("key.godless.wheel", InputConstants.Type.MOUSE,
            GLFW.GLFW_MOUSE_BUTTON_MIDDLE, CAT);
    static final boolean[] last = new boolean[3];

    @Mod.EventBusSubscriber(modid = GodlessMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) {
            e.register(A); e.register(B); e.register(C); e.register(WHEEL);
        }

        @SubscribeEvent
        public static void hud(RegisterGuiOverlaysEvent e) {
            e.registerAboveAll("energy", (gui, g, pt, w, h) -> {
                Minecraft mc = Minecraft.getInstance();
                if (mc.options.hideGui || ClientState.sel < 0) return;
                int bw = 100, x = w / 2 - bw / 2, y = h - 52;
                float frac = Math.max(0, Math.min(1, ClientState.energy / Math.max(1, ClientState.max)));
                g.fill(x - 1, y - 1, x + bw + 1, y + 6, 0xAA000000);
                g.fill(x, y, x + (int) (bw * frac), y + 5, 0xFF55FFFF);
                Component name = Power.values()[ClientState.sel].title();
                g.drawCenteredString(gui.getFont(), name, w / 2, y - 11, 0xFFFFFF);
            });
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
                if (d != last[i]) { last[i] = d; Net.CH.sendToServer(new Net.Action(0, i, d)); }
            }
            while (WHEEL.consumeClick()) if (mc.screen == null) mc.setScreen(new PowerScreen());
        }
    }
}
