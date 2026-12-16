package dev.godless;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Click: select / unlock. Shift+click: upgrade rank (I -> II -> III). */
public class PowerScreen extends Screen {
    private static final String[] ROMAN = {"I", "II", "III"};

    public PowerScreen() { super(Component.translatable("gui.godless.title")); }

    @Override
    protected void init() {
        Power[] ps = Power.values();
        int cols = 4, w = 112, h = 20, gap = 4;
        int rows = (ps.length + cols - 1) / cols;
        int x0 = (width - (cols * (w + gap) - gap)) / 2;
        int y0 = height / 2 - (rows * (h + gap)) / 2;
        for (int i = 0; i < ps.length; i++) {
            final int idx = i;
            boolean un = (ClientState.mask & (1 << i)) != 0;
            boolean sel = ClientState.sel == i;
            int rank = Math.min(3, (int) ((ClientState.ranks >> (2 * i)) & 3) + 1);
            String prefix = sel ? "\u00a7a> " : un ? "\u00a7f" : "\u00a78";
            Component label = Component.literal(prefix).append(ps[i].title());
            if (un) label = label.copy().append(Component.literal(" " + ROMAN[rank - 1]));
            Component tip = un
                    ? ps[i].hint().copy().append("\n").append(Component.translatable("gui.godless.upgrade", rank < 3 ? 30 * rank : 0))
                    : Component.translatable("gui.godless.locked", 30);
            addRenderableWidget(Button.builder(label, b -> {
                int type = !un ? 2 : (Screen.hasShiftDown() ? 3 : 1);
                ClientHooks.send(new Net.Action(type, idx, false));
                onClose();
            }).bounds(x0 + (i % cols) * (w + gap), y0 + (i / cols) * (h + gap), w, h).tooltip(Tooltip.create(tip)).build());
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, 14, 0xFFFFFF);
        super.render(g, mx, my, pt);
    }
}
