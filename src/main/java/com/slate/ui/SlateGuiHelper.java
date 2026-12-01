package com.slate.ui;

import com.slate.core.SlateGlState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

public class SlateGuiHelper {
    private static boolean openScreenSearched = false;
    private static Method openScreenMethod = null;

    private static boolean trSearched = false;
    private static Method trDrawShadowMethod = null; // (String, float, float, int, boolean) -> int
    private static Method trDrawPlainMethod = null;  // (String, int, int, int) -> int
    private static Method trWidthMethod = null;      // (String) -> int

    private static boolean mcTrFieldSearched = false;
    private static java.lang.reflect.Field mcTrField = null;

    public static Object getTextRenderer(Minecraft mc) {
        if (mc == null) return null;
        if (!mcTrFieldSearched) {
            mcTrFieldSearched = true;
            try {
                for (java.lang.reflect.Field f : mc.getClass().getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                    String tn = f.getType().getName();
                    if (tn.startsWith("java.") || tn.startsWith("org.") || tn.startsWith("com.google.")) continue;
                    f.setAccessible(true);
                    Object val = f.get(mc);
                    if (val == null) continue;
                    for (Method m : val.getClass().getMethods()) {
                        Class<?>[] p = m.getParameterTypes();
                        if (p.length == 5 && p[0] == String.class && p[1] == float.class && p[2] == float.class
                                && p[3] == int.class && p[4] == boolean.class && m.getReturnType() == int.class) {
                            mcTrField = f;
                            break;
                        }
                    }
                    if (mcTrField != null) break;
                }
            } catch (Throwable ignored) {}
        }
        if (mcTrField != null) {
            try { return mcTrField.get(mc); } catch (Throwable ignored) {}
        }
        return null;
    }

    public static void openScreen(Minecraft mc, Screen screen) {
        if (mc == null) return;
        if (!openScreenSearched) {
            openScreenSearched = true;
            for (Method m : mc.getClass().getMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 1 && Screen.class.isAssignableFrom(p[0]) && m.getReturnType() == void.class) {
                    openScreenMethod = m;
                    break;
                }
            }
        }
        if (openScreenMethod != null) {
            try {
                openScreenMethod.invoke(mc, screen);
            } catch (Throwable ignored) {}
        }
    }

    private static void ensureTextRenderer(Object textRenderer) {
        if (trSearched || textRenderer == null) return;
        trSearched = true;
        for (Method m : textRenderer.getClass().getMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 5 && p[0] == String.class && p[1] == float.class && p[2] == float.class
                    && p[3] == int.class && p[4] == boolean.class && m.getReturnType() == int.class) {
                trDrawShadowMethod = m;
            } else if (p.length == 4 && p[0] == String.class && p[1] == int.class && p[2] == int.class
                    && p[3] == int.class && m.getReturnType() == int.class) {
                if (trDrawPlainMethod == null) trDrawPlainMethod = m;
            } else if (p.length == 1 && p[0] == String.class && m.getReturnType() == int.class) {
                if (trWidthMethod == null) {
                    try {
                        Object res = m.invoke(textRenderer, "WWWW");
                        if (res instanceof Integer && ((Integer) res).intValue() >= 12) {
                            trWidthMethod = m;
                        }
                    } catch (Throwable ignored) {}
                }
            }
        }
    }

    public static int textWidth(Object textRenderer, String text) {
        if (textRenderer == null || text == null || text.isEmpty()) return 0;
        ensureTextRenderer(textRenderer);
        if (trWidthMethod != null) {
            try {
                return ((Integer) trWidthMethod.invoke(textRenderer, text)).intValue();
            } catch (Throwable ignored) {}
        }
        return text.length() * 6;
    }

    public static void drawText(Object textRenderer, String text, float x, float y, int argb, boolean shadow) {
        if (textRenderer == null || text == null || text.isEmpty()) return;
        ensureTextRenderer(textRenderer);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        try {
            if (trDrawShadowMethod != null) {
                trDrawShadowMethod.invoke(textRenderer, text, Float.valueOf(x), Float.valueOf(y),
                        Integer.valueOf(argb), Boolean.valueOf(shadow));
                return;
            }
            if (trDrawPlainMethod != null) {
                trDrawPlainMethod.invoke(textRenderer, text, Integer.valueOf(Math.round(x)),
                        Integer.valueOf(Math.round(y)), Integer.valueOf(argb));
            }
        } catch (Throwable ignored) {}
    }

    public static void drawCenteredText(Object textRenderer, String text, float cx, float y, int argb, boolean shadow) {
        int w = textWidth(textRenderer, text);
        drawText(textRenderer, text, cx - (w * 0.5F), y, argb, shadow);
    }

    public static String trimToWidth(Object textRenderer, String text, int maxWidth) {
        if (text == null || text.isEmpty()) return "";
        if (textWidth(textRenderer, text) <= maxWidth) return text;
        String dots = "..";
        int dotsW = textWidth(textRenderer, dots);
        int end = text.length();
        while (end > 0 && textWidth(textRenderer, text.substring(0, end)) + dotsW > maxWidth) {
            end--;
        }
        return text.substring(0, end) + dots;
    }

    public static List<String> wrapText(Object textRenderer, String text, int maxWidth) {
        List<String> lines = new ArrayList<String>();
        if (text == null || text.isEmpty()) return lines;
        String[] paragraphs = text.split("\n");
        for (int p = 0; p < paragraphs.length; p++) {
            String[] words = paragraphs[p].split(" ");
            StringBuilder cur = new StringBuilder();
            for (int i = 0; i < words.length; i++) {
                String word = words[i];
                String test = (cur.length() == 0) ? word : (cur.toString() + " " + word);
                if (textWidth(textRenderer, test) <= maxWidth || cur.length() == 0) {
                    if (cur.length() > 0) cur.append(' ');
                    cur.append(word);
                } else {
                    lines.add(cur.toString());
                    cur.setLength(0);
                    cur.append(word);
                }
            }
            if (cur.length() > 0) lines.add(cur.toString());
        }
        return lines;
    }

    public static void beginScissor(double x, double y, double w, double h, int screenW, int screenH) {
        if (screenW <= 0 || screenH <= 0) return;
        double sx = Display.getWidth() / (double) screenW;
        double sy = Display.getHeight() / (double) screenH;
        int px = (int) Math.floor(x * sx);
        int py = (int) Math.floor(Display.getHeight() - (y + h) * sy);
        int pw = Math.max(0, (int) Math.ceil(w * sx));
        int ph = Math.max(0, (int) Math.ceil(h * sy));
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(px, py, pw, ph);
    }

    public static void endScissor() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    public static void drawTogglePill(double x, double y, float anim01, int accentRgb) {
        double w = 22.0D;
        double h = 11.0D;
        int offRgb = SlateTheme.isLight() ? 0xCBD5E1 : 0x2A3142;
        int trackRgb = SlateTheme.blendRgb(offRgb, accentRgb, anim01);
        SlateGlState.drawRoundedRect(x, y, w, h, 5.5D, 0xEE000000 | trackRgb);
        double knobX = x + 1.5D + anim01 * (w - 11.0D);
        SlateGlState.drawRoundedRect(knobX, y + 1.5D, 8.0D, 8.0D, 4.0D, 0xFFFFFFFF);
    }

    public static boolean isInside(int mx, int my, double x, double y, double w, double h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
