package dev.godless;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Power picker (middle mouse). Click an unlocked power to select it, a locked one to unlock it. */
public class PowerScreen extends Screen {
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
            String prefix = sel ? "\u00a7a> " : un ? "\u00a7f" : "\u00a78";
            addRenderableWidget(Button.builder(Component.literal(prefix).append(ps[i].title()), b -> {
                Net.CH.sendToServer(new Net.Action(un ? 1 : 2, idx, false));
                onClose();
            }).bounds(x0 + (i % cols) * (w + gap), y0 + (i / cols) * (h + gap), w, h)
              .tooltip(Tooltip.create(un ? ps[i].hint() : Component.translatable("gui.godless.locked", 30))).build());
        }
    }

    @Override
    public void render(net.minecraft.client.gui.GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, 14, 0xFFFFFF);
        super.render(g, mx, my, pt);
    }
}
