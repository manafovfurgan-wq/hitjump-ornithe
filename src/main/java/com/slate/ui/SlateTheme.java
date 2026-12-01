package com.slate.ui;

import com.slate.core.SlateClient;

public class SlateTheme {
    private static long lastFrameNanos = 0L;
    private static float frameDeltaSec = 0.016F;

    public static void beginFrame() {
        long now = System.nanoTime();
        if (lastFrameNanos == 0L) {
            frameDeltaSec = 0.016F;
        } else {
            float dt = (now - lastFrameNanos) / 1_000_000_000.0F;
            frameDeltaSec = Math.max(0.001F, Math.min(0.05F, dt));
        }
        lastFrameNanos = now;
    }

    public static float dt() {
        return frameDeltaSec;
    }

    public static float approach(float current, float target, float speed) {
        float factor = 1.0F - (float) Math.exp(-speed * frameDeltaSec);
        float next = current + (target - current) * factor;
        return (Math.abs(target - next) < 0.002F) ? target : next;
    }

    public static float easeOutCubic(float t) {
        float c = Math.max(0.0F, Math.min(1.0F, t));
        float inv = 1.0F - c;
        return 1.0F - inv * inv * inv;
    }

    public static boolean isLight() {
        return SlateClient.get().uiThemeMode == SlateClient.THEME_LIGHT;
    }

    public static int panelAlpha(float multiplier) {
        int pct = Math.max(35, Math.min(100, SlateClient.get().uiTransparency));
        int a = Math.round((pct / 100.0F) * 255.0F * Math.max(0.0F, Math.min(1.0F, multiplier)));
        return Math.max(0, Math.min(255, a));
    }

    public static int accentRgb() {
        return SlateClient.get().uiAccentRgb & 0xFFFFFF;
    }

    public static int accentArgb(int alpha) {
        return ((Math.max(0, Math.min(255, alpha)) & 0xFF) << 24) | accentRgb();
    }

    public static int panelBg(float animAlpha) {
        int a = panelAlpha(animAlpha);
        int mode = SlateClient.get().uiThemeMode;
        if (mode == SlateClient.THEME_LIGHT) return (a << 24) | 0xEFF2F7;
        if (mode == SlateClient.THEME_DARK) return (a << 24) | 0x0A0B0E;
        return (a << 24) | 0x13161E; // Default Deep Slate
    }

    public static int headerBg(float animAlpha) {
        int a = panelAlpha(Math.min(1.0F, animAlpha * 1.08F));
        int mode = SlateClient.get().uiThemeMode;
        if (mode == SlateClient.THEME_LIGHT) return (a << 24) | 0xE2E7F0;
        if (mode == SlateClient.THEME_DARK) return (a << 24) | 0x111319;
        return (a << 24) | 0x191D28;
    }

    public static int rowBg(float hoverAmt, boolean active, float animAlpha) {
        int mode = SlateClient.get().uiThemeMode;
        int baseRgb;
        int hoverRgb;
        if (mode == SlateClient.THEME_LIGHT) {
            baseRgb = 0xE7ECF4;
            hoverRgb = 0xDCE3EE;
        } else if (mode == SlateClient.THEME_DARK) {
            baseRgb = 0x101218;
            hoverRgb = 0x1A1E28;
        } else {
            baseRgb = 0x171B24;
            hoverRgb = 0x222836;
        }
        int blended = blendRgb(baseRgb, hoverRgb, hoverAmt);
        if (active) {
            blended = blendRgb(blended, accentRgb(), isLight() ? 0.22F : 0.16F);
        }
        int a = panelAlpha(animAlpha * (active ? 0.96F : (0.55F + 0.35F * hoverAmt)));
        return (a << 24) | blended;
    }

    public static int drawerBg(float animAlpha) {
        int a = panelAlpha(animAlpha * 0.92F);
        int mode = SlateClient.get().uiThemeMode;
        if (mode == SlateClient.THEME_LIGHT) return (a << 24) | 0xE3E8F2;
        if (mode == SlateClient.THEME_DARK) return (a << 24) | 0x07080B;
        return (a << 24) | 0x0E1118;
    }

    public static int border(float animAlpha) {
        int a = Math.round((isLight() ? 110 : 75) * Math.max(0.0F, Math.min(1.0F, animAlpha)));
        int rgb = isLight() ? 0x94A3B8 : 0xFFFFFF;
        return (a << 24) | rgb;
    }

    public static int textPrimary() {
        return isLight() ? 0xFF151922 : 0xFFF1F5F9;
    }

    public static int textMuted() {
        return isLight() ? 0xFF5A657A : 0xFF94A3B8;
    }

    public static int inputBg(boolean focused) {
        int mode = SlateClient.get().uiThemeMode;
        int rgb;
        if (mode == SlateClient.THEME_LIGHT) rgb = focused ? 0xFFFFFF : 0xDCE3EE;
        else if (mode == SlateClient.THEME_DARK) rgb = focused ? 0x181B24 : 0x0E1016;
        else rgb = focused ? 0x232938 : 0x191E2A;
        return 0xE6000000 | rgb;
    }

    public static int blendRgb(int rgbA, int rgbB, float t) {
        float c = Math.max(0.0F, Math.min(1.0F, t));
        int r1 = (rgbA >> 16) & 0xFF, g1 = (rgbA >> 8) & 0xFF, b1 = rgbA & 0xFF;
        int r2 = (rgbB >> 16) & 0xFF, g2 = (rgbB >> 8) & 0xFF, b2 = rgbB & 0xFF;
        int r = Math.round(r1 + (r2 - r1) * c);
        int g = Math.round(g1 + (g2 - g1) * c);
        int b = Math.round(b1 + (b2 - b1) * c);
        return ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    public static String themeName(int mode) {
        if (mode == SlateClient.THEME_DARK) return "Dark";
        if (mode == SlateClient.THEME_LIGHT) return "Light";
        return "Default";
    }

    public static final int[] ACCENT_PRESETS = {
            0x2DD4BF, // Slate Teal
            0x38BDF8, // Ice Blue
            0x818CF8, // Indigo
            0xF472B6, // Rose
            0x4ADE80, // Emerald
            0xFBBF24, // Amber
            0xF87171, // Crimson
            0xE2E8F0  // Crisp Silver
    };
}
