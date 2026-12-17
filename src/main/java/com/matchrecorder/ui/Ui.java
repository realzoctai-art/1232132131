package com.matchrecorder.ui;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/** Shared colours and tiny drawing helpers so both screens look the same. */
public final class Ui {
    public static final int BG = 0xFF0E1116;
    public static final int PANEL = 0xFF171B22;
    public static final int PANEL_HOVER = 0xFF1E2430;
    public static final int BORDER = 0xFF2A323F;
    public static final int TEXT = 0xFFE6EAF0;
    public static final int MUTED = 0xFF8A94A6;
    public static final int ACCENT = 0xFF4C9AFF;
    public static final int GOOD = 0xFF3DDC84;
    public static final int WARN = 0xFFFFB020;
    public static final int BAD = 0xFFFF5C5C;

    private Ui() {}

    public static int gradeColor(String g) {
        return switch (g) {
            case "S", "A" -> GOOD;
            case "B" -> ACCENT;
            case "C" -> WARN;
            default -> BAD;
        };
    }

    public static int scoreColor(int s) { return s >= 75 ? GOOD : s >= 50 ? WARN : BAD; }

    public static Component bold(String s) { return Component.literal(s).withStyle(ChatFormatting.BOLD); }

    public static void text(GuiGraphics g, Font f, String s, int x, int y, int color) { g.drawString(f, s, x, y, color); }
    public static void text(GuiGraphics g, Font f, Component s, int x, int y, int color) { g.drawString(f, s, x, y, color); }

    public static void box(GuiGraphics g, int x, int y, int w, int h, int fill, int border) {
        g.fill(x, y, x + w, y + h, border);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    public static List<FormattedCharSequence> wrap(Font f, String s, int width) {
        return f.split(Component.literal(s), Math.max(20, width));
    }

    /** Scaled, centred text. If a Minecraft update changes the pose-stack API, this is the only place to fix. */
    public static void bigText(GuiGraphics g, Font f, String s, int cx, int cy, float scale, int color) {
        Component c = bold(s);
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(scale, scale);
        g.drawString(f, c, -f.width(c) / 2, -f.lineHeight / 2, color);
        g.pose().popMatrix();
    }

    public interface Painter { void paint(GuiGraphics g, int x, int y, int w, int h, boolean hovered); }

    /** A clickable rectangle that paints itself however we like. */
    public static class Flat extends Button {
        private final Painter painter;

        public Flat(int x, int y, int w, int h, Painter painter, Button.OnPress onPress) {
            super(x, y, w, h, Component.empty(), onPress, DEFAULT_NARRATION);
            this.painter = painter;
        }

        @Override
        public void renderContents(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            painter.paint(g, getX(), getY(), getWidth(), getHeight(), isHoveredOrFocused());
        }
    }

    /** Standard small button used for Back / Close / paging. */
    public static Flat pill(Font f, int x, int y, int w, int h, String label, Button.OnPress press) {
        return new Flat(x, y, w, h, (g, px, py, pw, ph, hov) -> {
            box(g, px, py, pw, ph, hov ? PANEL_HOVER : PANEL, hov ? ACCENT : BORDER);
            text(g, f, label, px + (pw - f.width(label)) / 2, py + (ph - f.lineHeight) / 2 + 1, TEXT);
        }, press);
    }
}
