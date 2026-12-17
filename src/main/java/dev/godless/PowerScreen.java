package dev.godless;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/** Radial power wheel. Click: select / unlock. Shift+click: upgrade rank (I -> II -> III). */
public class PowerScreen extends Screen {
    private static final String[] ROMAN = {"I", "II", "III"};
    private int hover = -1;

    public PowerScreen() { super(Component.translatable("gui.godless.title")); }

    private static void disk(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int hw = (int) Math.sqrt((double) r * r - (double) dy * dy);
            g.fill(cx - hw, cy + dy, cx + hw, cy + dy + 1, color);
        }
    }

    private int rankOf(int i) { return Math.min(3, (int) ((ClientState.ranks >> (2 * i)) & 3) + 1); }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        Power[] ps = Power.values();
        int n = ps.length;
        int cx = width / 2, cy = height / 2;
        int R = Math.max(78, Math.min(width, height) / 3);
        float time = (minecraft != null && minecraft.level != null ? minecraft.level.getGameTime() : 0) + pt;

        disk(g, cx, cy, R + 26, 0x55000000);
        disk(g, cx, cy, R - 24, 0xAA0C0C14);

        // decorative ring, tinted by the selected power
        int ringCol = ClientState.sel >= 0 ? PowerStyle.color(ClientState.sel) : 0x9090B0;
        for (int k = 0; k < 160; k++) {
            double a = k * Math.PI * 2 / 160;
            int a8 = 70 + (int) (50 * Math.sin(time * 0.1 + k * 0.2));
            g.fill((int) (cx + Math.cos(a) * (R + 22)), (int) (cy + Math.sin(a) * (R + 22)),
                    (int) (cx + Math.cos(a) * (R + 22)) + 2, (int) (cy + Math.sin(a) * (R + 22)) + 2, (a8 << 24) | ringCol);
        }

        hover = -1;
        for (int i = 0; i < n; i++) {
            double a = Math.toRadians(-90 + i * 360.0 / n);
            int x = cx + (int) Math.round(Math.cos(a) * R), y = cy + (int) Math.round(Math.sin(a) * R);
            boolean hov = Math.abs(mx - x) <= 14 && Math.abs(my - y) <= 14;
            if (hov) hover = i;
            boolean un = (ClientState.mask & (1 << i)) != 0;
            boolean sel = ClientState.sel == i;
            int rgb = PowerStyle.color(i);
            int bg = un ? ((sel ? 0xBB : 0x77) << 24) | rgb : 0xAA151515;
            if (un && !sel) bg = 0xAA1A1F2B;
            g.fill(x - 13, y - 13, x + 13, y + 13, bg);
            g.renderOutline(x - 13, y - 13, 26, 26, hov ? 0xFFFFFFFF : sel ? 0xFF000000 | rgb : un ? 0x88000000 | rgb : 0x66666666);
            g.renderItem(PowerStyle.icon(i), x - 8, y - 8);
            if (!un) g.fill(x - 13, y - 13, x + 13, y + 13, 0xAA000000);
            if (un) for (int r = 0; r < rankOf(i); r++) g.fill(x - 7 + r * 5, y + 9, x - 4 + r * 5, y + 11, 0xFFFFD84A);
        }

        // centre info panel
        if (hover >= 0) {
            Power p = ps[hover];
            int rgb = PowerStyle.color(hover);
            boolean un = (ClientState.mask & (1 << hover)) != 0;
            g.drawCenteredString(font, p.title(), cx, cy - 34, 0xFF000000 | rgb);
            List<FormattedCharSequence> lines = font.split(un ? p.hint() : Component.translatable("gui.godless.locked", 30), (R - 24) * 2 - 24);
            int yy = cy - 18;
            for (FormattedCharSequence l : lines) { g.drawString(font, l, cx - font.width(l) / 2, yy, 0xFFE8E8E8, false); yy += 10; }
            Component status = !un ? Component.translatable("gui.godless.click_unlock")
                    : rankOf(hover) < 3 ? Component.translatable("gui.godless.rank", ROMAN[rankOf(hover) - 1]).append("  ")
                            .append(Component.translatable("gui.godless.upgrade", 30 * rankOf(hover)))
                    : Component.translatable("gui.godless.rank", "III").append(" MAX");
            g.drawCenteredString(font, status, cx, cy + 34, 0xFFFFD84A);
        } else {
            g.drawCenteredString(font, title, cx, cy - 18, 0xFFFFFFFF);
            g.drawCenteredString(font, (int) ClientState.energy + " / " + (int) ClientState.max, cx, cy - 4, 0xFF7FE9FF);
        }
        ClientSetup.watermark(font, g, width, height, pt);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (hover >= 0 && button == 0) {
            boolean un = (ClientState.mask & (1 << hover)) != 0;
            int type = !un ? 2 : (Screen.hasShiftDown() ? 3 : 1);
            ClientHooks.send(new Net.Action(type, hover, false));
            onClose();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }
}
