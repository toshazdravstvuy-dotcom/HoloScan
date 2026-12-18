package com.holoscan.hud.client;

import com.holoscan.hud.HoloScan;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Holographic drawing primitives: glow, corner nodes, dithering, scanlines. */
final class Holo {
    private Holo() {}

    static final int GREEN = 0x4DFF6E, RED = 0xFF3B3B, AMBER = 0xFFC233, WHITE = 0xE8FFE8;
    private static final ResourceLocation DITHER = new ResourceLocation(HoloScan.ID, "textures/gui/dither.png");
    private static final ResourceLocation SCAN = new ResourceLocation(HoloScan.ID, "textures/gui/scanlines.png");

    static int argb(int alpha, int rgb) {
        return (alpha << 24) | rgb;
    }

    /** Green to amber to red as the value drops. */
    static int level(float fraction) {
        return fraction <= 0.15f ? RED : fraction <= 0.4f ? AMBER : GREEN;
    }

    private static void frame(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    private static void texture(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h,
                                float v, int rgb, float alpha) {
        RenderSystem.enableBlend();
        g.setColor((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, alpha);
        g.blit(tex, x, y, 0f, v, w, h, 16, 16);
        g.setColor(1f, 1f, 1f, 1f);
    }

    /** Dark glass with dither and scanlines over the whole screen. */
    static void backdrop(GuiGraphics g, int w, int h) {
        g.fill(0, 0, w, h, 0xD0010603);
        texture(g, DITHER, 0, 0, w, h, 0f, GREEN, 0.07f);
        float roll = (System.currentTimeMillis() % 1600) / 100f;
        texture(g, SCAN, 0, 0, w, h, -roll, GREEN, 0.10f);
    }

    /** A panel with an optional title. open goes 0..1 for the appear animation. */
    static void panel(GuiGraphics g, Font font, int x, int y, int w, int h, int rgb, String title, float open) {
        int shown = Math.max(3, (int) (h * Math.min(1f, open)));
        g.fill(x, y, x + w, y + shown, 0x99041006);
        texture(g, DITHER, x, y, w, shown, 0f, rgb, 0.16f);
        float roll = (System.currentTimeMillis() % 1600) / 100f;
        texture(g, SCAN, x, y, w, shown, -roll, rgb, 0.12f);
        frame(g, x - 2, y - 2, w + 4, shown + 4, argb(0x22, rgb));
        frame(g, x - 1, y - 1, w + 2, shown + 2, argb(0x55, rgb));
        frame(g, x, y, w, shown, argb(0xE0, rgb));
        for (int cx : new int[] {x, x + w}) {
            for (int cy : new int[] {y, y + shown}) {
                g.fill(cx - 3, cy - 3, cx + 3, cy + 3, argb(0x44, rgb));
                g.fill(cx - 2, cy - 2, cx + 2, cy + 2, 0xFF000000 | WHITE);
            }
        }
        if (title != null && open >= 1f) {
            text(g, font, font.plainSubstrByWidth(title, w - 8), x + 4, y + 3, rgb);
            g.fill(x + 3, y + 12, x + w - 3, y + 13, argb(0x88, rgb));
        }
    }

    static void text(GuiGraphics g, Font font, String s, int x, int y, int rgb) {
        int glow = argb(0x40, rgb);
        g.drawString(font, s, x - 1, y, glow, false);
        g.drawString(font, s, x + 1, y, glow, false);
        g.drawString(font, s, x, y - 1, glow, false);
        g.drawString(font, s, x, y + 1, glow, false);
        g.drawString(font, s, x, y, 0xFF000000 | rgb, false);
    }

    static void bar(GuiGraphics g, int x, int y, int w, float fraction, int rgb) {
        int filled = Math.round(w * Math.max(0f, Math.min(1f, fraction)));
        g.fill(x, y, x + w, y + 3, argb(0x40, rgb));
        for (int i = 0; i < filled; i += 3) g.fill(x + i, y, x + Math.min(i + 2, filled), y + 3, 0xFF000000 | rgb);
    }

    static void wave(GuiGraphics g, int x, int y, int w, int rgb) {
        double t = System.currentTimeMillis() / 250.0;
        for (int i = 0; i < w; i++) {
            int dy = (int) Math.round(Math.sin(i / 7.0 + t) * 3);
            g.fill(x + i, y + 3 + dy, x + i + 1, y + 5 + dy, argb(0xCC, rgb));
        }
    }
}
