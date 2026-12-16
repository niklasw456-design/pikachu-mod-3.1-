package de.texturemixer.gui;

import de.texturemixer.MixerConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Crystal Glow: An/Aus, Stärke und Farbe des Leuchtens um End Crystals. */
public class CrystalGlowScreen extends Screen {
    private final Screen parent;
    private int pxL, pxR, pyT, pyB, rx, rw, ctlX, ctlW;
    private boolean wasLeft, mouseInit, drag;

    public CrystalGlowScreen(Screen parent) {
        super(Component.literal("Crystal Glow"));
        this.parent = parent;
    }

    private MixerConfig c() {
        return MixerConfig.get();
    }

    @Override
    protected void init() {
        int w = Math.min(this.width - 16, 340);
        int h = Math.min(this.height - 16, 190);
        pxL = (this.width - w) / 2;
        pxR = pxL + w;
        pyT = (this.height - h) / 2;
        pyB = pyT + h;
        rx = pxL + 14;
        rw = w - 28;
        ctlX = pxL + w / 2 - 20;
        ctlW = pxR - 14 - ctlX;
    }

    private int rowY(int i) {
        return pyT + 40 + i * 28;
    }

    private int tw(String s) {
        return this.font.width(MonoFont.text(s));
    }

    private void txt(GuiGraphicsExtractor ctx, String s, int x, int y, int color) {
        ctx.text(this.font, MonoFont.text(s), x, y, color, false);
    }

    private static boolean in(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void click(int mx, int my) {
        MixerConfig c = c();
        if (in(mx, my, ctlX, rowY(0), ctlW, 20)) {
            c.crystalGlowOn = !c.crystalGlowOn;
            c.save();
        }
        if (in(mx, my, ctlX, rowY(1), ctlW - 40, 20)) drag = true;
        if (in(mx, my, ctlX + 24, rowY(2), ctlW - 24, 20)) {
            this.minecraft.gui.setScreen(new ColorPickScreen(this, "Glow Color", c.crystalGlowColor, rgb -> {
                if (rgb >= 0) {
                    c.crystalGlowColor = rgb & 0xFFFFFF;
                    c.save();
                }
            }));
        }
        if (in(mx, my, rx + rw / 2 - 40, pyB - 32, 80, 22)) onClose();
    }

    private void handleMouse(int mx, int my) {
        if (this.minecraft == null) return;
        long h = this.minecraft.getWindow().handle();
        boolean left = GLFW.glfwGetMouseButton(h, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (!mouseInit) {
            mouseInit = true;
            wasLeft = left;
            return;
        }
        boolean press = left && !wasLeft;
        wasLeft = left;
        if (press) click(mx, my);
        if (!left) {
            if (drag) c().save();
            drag = false;
        }
        if (left && drag) {
            float v = Math.max(0f, Math.min(1f, (mx - ctlX) / (float) (ctlW - 40)));
            c().crystalGlowStrength = Math.round((0.1f + v * 0.9f) * 100f) / 100f;
        }
    }

    @Override
    public void onClose() {
        c().save();
        this.minecraft.gui.setScreen(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        handleMouse(mx, my);
        Theme.update();
        MixerConfig c = c();
        ctx.fill(0, 0, this.width, this.height, Theme.scrim());
        Fx.window(ctx, pxL, pyT, pxR - pxL, pyB - pyT, 10, 1f);
        Fx.roundRect(ctx, pxL + 1, pyT + 1, pxR - pxL - 2, 27, 9, Theme.header(), true, false);
        Fx.rectF(ctx, pxL + 8, pyT + 28f, pxR - pxL - 16, 0.6f, Theme.border());
        Fx.rectF(ctx, pxL + 8, pyT + 27.7f, 60, 1f, Theme.accent());
        txt(ctx, "CRYSTAL GLOW", pxL + 14, pyT + 10, Theme.text());

        txt(ctx, "Crystal Glow", rx, rowY(0) + 6, Theme.text());
        txt(ctx, "Strength", rx, rowY(1) + 6, Theme.text());
        txt(ctx, "Color", rx, rowY(2) + 6, Theme.text());

        boolean on = c.crystalGlowOn;
        boolean h0 = in(mx, my, ctlX, rowY(0), ctlW, 20);
        Fx.panel(ctx, ctlX, rowY(0), ctlW, 20, on ? Theme.accentFill() : (h0 ? Theme.field() : Theme.button()),
                on ? Theme.accent() : (h0 ? Theme.hoverBorder() : Theme.border()), 4);
        String l = on ? "ON" : "OFF";
        txt(ctx, l, ctlX + (ctlW - tw(l)) / 2, rowY(0) + 6, on ? Theme.accentText() : Theme.text());

        float v = (c.crystalGlowStrength - 0.1f) / 0.9f;
        int sw = ctlW - 40;
        Fx.roundRect(ctx, ctlX, rowY(1) + 8, sw, 4, 2, Theme.border());
        int fw = Math.round(sw * v);
        Fx.roundRect(ctx, ctlX, rowY(1) + 8, Math.max(4, fw), 4, 2, Theme.accent());
        Fx.roundRect(ctx, ctlX + fw - 5, rowY(1) + 5, 10, 10, 5, Theme.accent());
        txt(ctx, Math.round(c.crystalGlowStrength * 100) + "%", ctlX + sw + 8, rowY(1) + 6, Theme.text());

        Fx.panel(ctx, ctlX, rowY(2), 20, 20, 0xFF000000 | c.crystalGlowColor, Theme.border(), 4);
        boolean h2 = in(mx, my, ctlX + 24, rowY(2), ctlW - 24, 20);
        Fx.panel(ctx, ctlX + 24, rowY(2), ctlW - 24, 20, h2 ? Theme.field() : Theme.button(), h2 ? Theme.hoverBorder() : Theme.border(), 4);
        String pl = "Pick color";
        txt(ctx, pl, ctlX + 24 + (ctlW - 24 - tw(pl)) / 2, rowY(2) + 6, Theme.text());

        boolean hb = in(mx, my, rx + rw / 2 - 40, pyB - 32, 80, 22);
        Fx.panel(ctx, rx + rw / 2 - 40, pyB - 32, 80, 22, hb ? Theme.field() : Theme.button(), hb ? Theme.hoverBorder() : Theme.border(), 4);
        txt(ctx, "Back", rx + rw / 2 - tw("Back") / 2, pyB - 25, Theme.text());
    }
}
