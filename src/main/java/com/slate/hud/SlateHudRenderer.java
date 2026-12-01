package com.slate.hud;

import com.slate.core.SlateClient;
import com.slate.core.SlateGlState;
import com.slate.ui.SlateGuiHelper;
import com.slate.ui.SlateTheme;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.util.ArrayDeque;
import java.util.Deque;

public class SlateHudRenderer {
    private static final Deque<Long> FRAME_TIMES = new ArrayDeque<Long>();
    private static final Deque<Long> LMB_CLICKS = new ArrayDeque<Long>();
    private static final Deque<Long> RMB_CLICKS = new ArrayDeque<Long>();

    private static boolean prevLmb = false;
    private static boolean prevRmb = false;

    public static void onRenderFrame() {
        SlateTheme.beginFrame();
        long now = System.currentTimeMillis();

        // 1. Real FPS sliding 1-second window
        FRAME_TIMES.addLast(Long.valueOf(now));
        while (!FRAME_TIMES.isEmpty() && now - FRAME_TIMES.peekFirst().longValue() > 1000L) {
            FRAME_TIMES.pollFirst();
        }

        // 2. Live LMB / RMB CPS rising-edge detection
        try {
            boolean lmb = Mouse.isButtonDown(0);
            boolean rmb = Mouse.isButtonDown(1);
            if (lmb && !prevLmb) LMB_CLICKS.addLast(Long.valueOf(now));
            if (rmb && !prevRmb) RMB_CLICKS.addLast(Long.valueOf(now));
            prevLmb = lmb;
            prevRmb = rmb;
        } catch (Throwable ignored) {}

        while (!LMB_CLICKS.isEmpty() && now - LMB_CLICKS.peekFirst().longValue() > 1000L) {
            LMB_CLICKS.pollFirst();
        }
        while (!RMB_CLICKS.isEmpty() && now - RMB_CLICKS.peekFirst().longValue() > 1000L) {
            RMB_CLICKS.pollFirst();
        }
    }

    public static int getRealFps() {
        return Math.max(1, FRAME_TIMES.size());
    }

    public static int getLmbCps() {
        return LMB_CLICKS.size();
    }

    public static int getRmbCps() {
        return RMB_CLICKS.size();
    }

    /**
     * Renders the signature Slate.gg HUD card: optional multi-layer outer glow +
     * customizable subtle white (or custom-colored) translucent background + crisp hairline border.
     */
    public static void drawHudCard(
            double x, double y, double w, double h, double radius,
            boolean bgEnabled, int bgRgb, int bgOpacityPct,
            boolean glowEnabled, int glowRgb, int glowStrength, int glowOpacityPct
    ) {
        if (w <= 0.0D || h <= 0.0D) return;

        // 1. Multi-layer soft outer HUD glow
        if (glowEnabled && glowOpacityPct > 0 && glowStrength > 0) {
            int layers = Math.max(1, Math.min(6, glowStrength + 1));
            float baseA = (glowOpacityPct / 100.0F) * 0.24F;
            GL11.glPushAttrib(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_ENABLE_BIT);
            try {
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
                for (int i = 1; i <= layers; i++) {
                    double expand = i * 1.65D;
                    int a = Math.max(1, Math.min(255, Math.round((baseA / i) * 255.0F)));
                    SlateGlState.drawRoundedRect(
                            x - expand, y - expand,
                            w + expand * 2.0D, h + expand * 2.0D,
                            radius + expand * 0.5D,
                            (a << 24) | (glowRgb & 0xFFFFFF)
                    );
                }
            } finally {
                GL11.glPopAttrib();
            }
        }

        // 2. Subtle frosted white / custom background panel
        if (bgEnabled && bgOpacityPct > 0) {
            int bgA = Math.max(0, Math.min(255, Math.round((bgOpacityPct / 100.0F) * 255.0F)));
            SlateGlState.drawRoundedRect(x, y, w, h, radius, (bgA << 24) | (bgRgb & 0xFFFFFF));

            // Crisp translucent edge highlight so the subtle white panel pops cleanly
            int borderA = Math.max(14, Math.min(115, Math.round(bgA * 0.72F + 18.0F)));
            SlateGlState.drawRoundedOutline(x, y, w, h, radius, 1.0F, (borderA << 24) | (bgRgb & 0xFFFFFF));
        }
    }

    public static void drawHudCardFromGlobal(double x, double y, double w, double h, double radius) {
        SlateClient c = SlateClient.get();
        drawHudCard(
                x, y, w, h, radius,
                c.universalHudSubtleBg, c.universalHudBgRgb, c.universalHudBgOpacity,
                c.universalHudGlow, c.universalHudGlowRgb, c.universalHudGlowStrength, c.universalHudGlowOpacity
        );
    }

    /**
     * Renders text with an animated multi-stop gradient (2, 3, or 4 colors).
     */
    public static void drawGradientText(
            Object tr, String text, float x, float y,
            int[] paletteRgb, float speed, float verticalPhase, boolean shadow
    ) {
        if (tr == null || text == null || text.isEmpty() || paletteRgb == null || paletteRgb.length == 0) return;
        if (paletteRgb.length == 1) {
            SlateGuiHelper.drawText(tr, text, x, y, 0xFF000000 | (paletteRgb[0] & 0xFFFFFF), shadow);
            return;
        }

        double timePhase = ((System.currentTimeMillis() % 120000L) / 2600.0D) * Math.max(0.1D, speed);
        float curX = x;
        int len = text.length();

        for (int i = 0; i < len; i++) {
            String ch = text.substring(i, i + 1);
            float t = (float) ((timePhase + verticalPhase + (i / (double) Math.max(6, len)) * 0.45D) % 1.0D);
            if (t < 0.0F) t += 1.0F;
            int rgb = sampleMultiStop(paletteRgb, t);
            SlateGuiHelper.drawText(tr, ch, curX, y, 0xFF000000 | rgb, shadow);
            curX += SlateGuiHelper.textWidth(tr, ch);
        }
    }

    public static int sampleMultiStop(int[] colors, float t01) {
        int n = colors.length;
        if (n == 1) return colors[0] & 0xFFFFFF;
        // Seamless loop back to color 0 so wave never jumps
        float scaled = (t01 - (float) Math.floor(t01)) * n;
        int idxA = ((int) Math.floor(scaled)) % n;
        int idxB = (idxA + 1) % n;
        float frac = scaled - (float) Math.floor(scaled);
        return SlateTheme.blendRgb(colors[idxA] & 0xFFFFFF, colors[idxB] & 0xFFFFFF, frac);
    }
}
