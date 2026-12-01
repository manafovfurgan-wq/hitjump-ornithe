package com.slate.core;

import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

public class SlateRenderBridge {
    public static Minecraft cachedClient = null;

    private static boolean posFieldsSearched = false;
    private static Field prevXField, prevYField, prevZField;
    private static Field curXField, curYField, curZField;

    private static boolean guiScaleSearched = false;
    private static Field optionsField = null;
    private static Field guiScaleField = null;

    public static void updateClient(Minecraft mc) {
        if (mc != null) {
            cachedClient = mc;
        }
    }

    public static int getScaleFactor(Minecraft mc) {
        int displayW = Math.max(1, Display.getWidth());
        int displayH = Math.max(1, Display.getHeight());
        int configured = readGuiScaleOption(mc);
        int target = (configured <= 0) ? 1000 : configured;

        int scale = 1;
        while (scale < target && displayW / (scale + 1) >= 320 && displayH / (scale + 1) >= 240) {
            scale++;
        }
        return Math.max(1, scale);
    }

    public static int getScaledWidth(Minecraft mc) {
        int scale = getScaleFactor(mc);
        return (int) Math.ceil(Display.getWidth() / (double) scale);
    }

    public static int getScaledHeight(Minecraft mc) {
        int scale = getScaleFactor(mc);
        return (int) Math.ceil(Display.getHeight() / (double) scale);
    }

    public static void renderWorldPass(float tickDelta) {
        Minecraft mc = cachedClient;
        if (mc == null || mc.player == null || mc.world == null) return;
        double[] cam = getInterpolatedPlayerPos(mc.player, tickDelta);
        com.slate.render.SlateWorldUtil.captureFrame(mc, tickDelta, cam[0], cam[1], cam[2]);
        SlateHooks.onRenderWorld(mc, tickDelta, cam[0], cam[1], cam[2]);
    }

    public static void renderHudPass(float tickDelta) {
        Minecraft mc = cachedClient;
        if (mc == null || mc.player == null || mc.world == null) return;
        // Never draw HUD over open inventory/menus — eliminates dark inventory overlay bugs
        if (mc.screen != null) return;

        int sw = getScaledWidth(mc);
        int sh = getScaledHeight(mc);

        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glOrtho(0.0D, sw, sh, 0.0D, 1000.0D, 3000.0D);

        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glTranslated(0.0D, 0.0D, -2000.0D);

        try {
            SlateHooks.onRenderHud(mc, sw, sh, tickDelta);
        } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopAttrib();
        }
    }

    public static double[] getInterpolatedPlayerPos(Object entity, float tickDelta) {
        ensurePosFields(entity);
        if (curXField == null || prevXField == null || entity == null) {
            return new double[]{0.0D, 0.0D, 0.0D};
        }
        try {
            double px = prevXField.getDouble(entity);
            double py = prevYField.getDouble(entity);
            double pz = prevZField.getDouble(entity);
            double x = px + (curXField.getDouble(entity) - px) * tickDelta;
            double y = py + (curYField.getDouble(entity) - py) * tickDelta;
            double z = pz + (curZField.getDouble(entity) - pz) * tickDelta;
            return new double[]{x, y, z};
        } catch (Throwable ignored) {
            return new double[]{0.0D, 0.0D, 0.0D};
        }
    }

    private static void ensurePosFields(Object entity) {
        if (posFieldsSearched || entity == null) return;
        posFieldsSearched = true;
        Class<?> cls = entity.getClass();
        Class<?> entityRoot = cls;
        while (cls != null && cls != Object.class && !cls.getName().startsWith("java.")) {
            entityRoot = cls;
            cls = cls.getSuperclass();
        }
        try {
            // In 1.8.9 Entity, prevX/Y/Z and x/y/z appear as consecutive double triples
            Field[] fields = entityRoot.getDeclaredFields();
            Field[] dFields = new Field[fields.length];
            int count = 0;
            for (int i = 0; i < fields.length; i++) {
                if (!Modifier.isStatic(fields[i].getModifiers()) && fields[i].getType() == double.class) {
                    fields[i].setAccessible(true);
                    dFields[count++] = fields[i];
                }
            }
            if (count >= 6) {
                prevXField = dFields[0];
                prevYField = dFields[1];
                prevZField = dFields[2];
                curXField = dFields[3];
                curYField = dFields[4];
                curZField = dFields[5];
            }
        } catch (Throwable ignored) {
        }
    }

    private static int readGuiScaleOption(Minecraft mc) {
        if (mc == null) return 0;
        if (!guiScaleSearched) {
            guiScaleSearched = true;
            try {
                for (Field f : mc.getClass().getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                    String tn = f.getType().getName().toLowerCase();
                    if (tn.contains("option") || tn.contains("settings")) {
                        f.setAccessible(true);
                        Object opts = f.get(mc);
                        if (opts == null) continue;
                        for (Field of : opts.getClass().getDeclaredFields()) {
                            if (!Modifier.isStatic(of.getModifiers()) && of.getType() == int.class) {
                                String fn = of.getName().toLowerCase();
                                if (fn.contains("guiscale") || fn.equals("guiScale".toLowerCase())) {
                                    of.setAccessible(true);
                                    optionsField = f;
                                    guiScaleField = of;
                                    break;
                                }
                            }
                        }
                        if (guiScaleField != null) break;
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (optionsField != null && guiScaleField != null) {
            try {
                Object opts = optionsField.get(mc);
                if (opts != null) return guiScaleField.getInt(opts);
            } catch (Throwable ignored) {}
        }
        return 0;
    }
}
