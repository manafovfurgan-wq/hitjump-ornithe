package com.slate.render;

import com.slate.core.SlateGlState;
import net.minecraft.client.Minecraft;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.FloatBuffer;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class SlateWorldUtil {
    private static final FloatBuffer MV_BUF = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer PR_BUF = BufferUtils.createFloatBuffer(16);
    private static final float[] MODELVIEW = new float[16];
    private static final float[] PROJECTION = new float[16];

    public static boolean matricesValid = false;
    public static double camX = 0.0D, camY = 0.0D, camZ = 0.0D;
    public static float lastTickDelta = 0.0F;

    private static boolean entityFieldsSearched = false;
    private static Class<?> entityRootClass = null;
    private static Field prevXField, prevYField, prevZField;
    private static Field curXField, curYField, curZField;
    private static Field widthField, heightField;
    private static Field eyeHeightFallback = null;
    private static Field deadField = null;
    private static Field dataTrackerField = null;
    private static Field trackerMapField = null;
    private static Field watchableValField = null;

    private static boolean nameMethodSearched = false;
    private static Method entityGetNameMethod = null;
    private static Method entityDisplayNameMethod = null;

    public static void captureFrame(Minecraft mc, float tickDelta, double cx, double cy, double cz) {
        if (mc == null || mc.player == null) {
            matricesValid = false;
            return;
        }
        camX = cx;
        camY = cy;
        camZ = cz;
        lastTickDelta = tickDelta;

        MV_BUF.clear();
        PR_BUF.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MV_BUF);
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, PR_BUF);
        MV_BUF.get(MODELVIEW);
        PR_BUF.get(PROJECTION);
        matricesValid = true;

        ensureEntityFields(mc.player);
    }

    /**
     * Projects camera-relative 3D coordinates into scaled 2D HUD coordinates [sx, sy, ndcZ].
     * Returns null if behind camera or outside clip frustum.
     */
    public static float[] projectToScreen(double relX, double relY, double relZ, int screenW, int screenH) {
        if (!matricesValid) return null;
        float x = (float) relX;
        float y = (float) relY;
        float z = (float) relZ;

        float ex = MODELVIEW[0] * x + MODELVIEW[4] * y + MODELVIEW[8] * z + MODELVIEW[12];
        float ey = MODELVIEW[1] * x + MODELVIEW[5] * y + MODELVIEW[9] * z + MODELVIEW[13];
        float ez = MODELVIEW[2] * x + MODELVIEW[6] * y + MODELVIEW[10] * z + MODELVIEW[14];
        float ew = MODELVIEW[3] * x + MODELVIEW[7] * y + MODELVIEW[11] * z + MODELVIEW[15];

        float cx = PROJECTION[0] * ex + PROJECTION[4] * ey + PROJECTION[8] * ez + PROJECTION[12] * ew;
        float cy = PROJECTION[1] * ex + PROJECTION[5] * ey + PROJECTION[9] * ez + PROJECTION[13] * ew;
        float cz = PROJECTION[2] * ex + PROJECTION[6] * ey + PROJECTION[10] * ez + PROJECTION[14] * ew;
        float cw = PROJECTION[3] * ex + PROJECTION[7] * ey + PROJECTION[11] * ez + PROJECTION[15] * ew;

        if (cw <= 0.0001F) return null;
        float ndcX = cx / cw;
        float ndcY = cy / cw;
        float ndcZ = cz / cw;
        if (ndcZ < -1.0F || ndcZ > 1.0F) return null;

        float sx = (ndcX * 0.5F + 0.5F) * screenW;
        float sy = (1.0F - (ndcY * 0.5F + 0.5F)) * screenH;
        return new float[]{sx, sy, ndcZ};
    }

    public static List<?> getLoadedEntities(Minecraft mc) {
        if (mc == null || mc.world == null || mc.player == null) return Collections.emptyList();
        List<?> best = null;
        try {
            Class<?> wc = mc.world.getClass();
            while (wc != null && wc != Object.class && !wc.getName().startsWith("java.")) {
                for (Field f : wc.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || !List.class.isAssignableFrom(f.getType())) continue;
                    f.setAccessible(true);
                    Object v = f.get(mc.world);
                    if (v instanceof List) {
                        List<?> l = (List<?>) v;
                        if (l.contains(mc.player) && (best == null || l.size() > best.size())) {
                            best = l;
                        }
                    }
                }
                wc = wc.getSuperclass();
            }
        } catch (Throwable ignored) {}
        return (best != null) ? best : Collections.emptyList();
    }

    public static List<?> getLoadedPlayers(Minecraft mc) {
        if (mc == null || mc.world == null || mc.player == null) return Collections.emptyList();
        List<?> smallest = null;
        try {
            Class<?> wc = mc.world.getClass();
            while (wc != null && wc != Object.class && !wc.getName().startsWith("java.")) {
                for (Field f : wc.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || !List.class.isAssignableFrom(f.getType())) continue;
                    f.setAccessible(true);
                    Object v = f.get(mc.world);
                    if (v instanceof List) {
                        List<?> l = (List<?>) v;
                        if (l.contains(mc.player) && (smallest == null || l.size() < smallest.size())) {
                            smallest = l;
                        }
                    }
                }
                wc = wc.getSuperclass();
            }
        } catch (Throwable ignored) {}
        return (smallest != null) ? smallest : Collections.emptyList();
    }

    public static boolean isPlayerEntity(Minecraft mc, Object entity) {
        if (mc == null || entity == null || mc.player == null) return false;
        Class<?> playerSuper = mc.player.getClass().getSuperclass();
        if (playerSuper != null && playerSuper.getSuperclass() != null) {
            return playerSuper.getSuperclass().isInstance(entity);
        }
        return getLoadedPlayers(mc).contains(entity);
    }

    /**
     * Returns [minX, minY, minZ, maxX, maxY, maxZ, cx, cy, cz, width, height] in world space.
     */
    public static double[] getEntityBounds(Object ent, float tickDelta) {
        if (ent == null) return null;
        ensureEntityFields(ent);
        if (curXField == null || prevXField == null) return null;
        try {
            double px = prevXField.getDouble(ent);
            double py = prevYField.getDouble(ent);
            double pz = prevZField.getDouble(ent);
            double x = px + (curXField.getDouble(ent) - px) * tickDelta;
            double y = py + (curYField.getDouble(ent) - py) * tickDelta;
            double z = pz + (curZField.getDouble(ent) - pz) * tickDelta;

            double w = 0.6D;
            double h = 1.8D;
            if (widthField != null && heightField != null) {
                float wf = widthField.getFloat(ent);
                float hf = heightField.getFloat(ent);
                if (wf > 0.05F && wf < 10.0F) w = wf;
                if (hf > 0.05F && hf < 10.0F) h = hf;
            }
            double hw = w * 0.5D;
            return new double[]{
                    x - hw, y, z - hw,
                    x + hw, y + h, z + hw,
                    x, y + h * 0.5D, z,
                    w, h
            };
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static double distanceToCam(double x, double y, double z) {
        double dx = x - camX;
        double dy = y - camY;
        double dz = z - camZ;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public static boolean isEntityDead(Object ent) {
        if (ent == null) return true;
        if (deadField != null) {
            try {
                if (deadField.getBoolean(ent)) return true;
            } catch (Throwable ignored) {}
        }
        float hp = getEntityHealth(ent);
        return (hp >= 0.0F && hp <= 0.001F);
    }

    public static boolean isEntityInvisible(Object ent) {
        if (ent == null) return false;
        Object flagsObj = readDataTrackerValue(ent, 0);
        if (flagsObj instanceof Byte) {
            return ((((Byte) flagsObj).byteValue() & 32) != 0);
        }
        try {
            Method m = ent.getClass().getMethod("isInvisible");
            Object res = m.invoke(ent);
            if (res instanceof Boolean) return ((Boolean) res).booleanValue();
        } catch (Throwable ignored) {}
        return false;
    }

    /**
     * Reads 1.8.9 DataWatcher index 6 (LivingEntity health). Returns -1F for non-living entities.
     */
    public static float getEntityHealth(Object ent) {
        Object val = readDataTrackerValue(ent, 6);
        if (val instanceof Float) {
            return ((Float) val).floatValue();
        }
        return -1.0F;
    }

    public static String getEntityDisplayName(Object ent) {
        if (ent == null) return "";
        if (!nameMethodSearched) {
            nameMethodSearched = true;
            for (Method m : ent.getClass().getMethods()) {
                if (m.getParameterTypes().length != 0) continue;
                String n = m.getName().toLowerCase();
                if (m.getReturnType() == String.class && (n.contains("name") || n.equals("getname"))) {
                    if (entityGetNameMethod == null) entityGetNameMethod = m;
                } else if (n.contains("displayname")) {
                    entityDisplayNameMethod = m;
                }
            }
        }
        try {
            if (entityDisplayNameMethod != null) {
                Object comp = entityDisplayNameMethod.invoke(ent);
                if (comp != null) {
                    for (Method cm : comp.getClass().getMethods()) {
                        if (cm.getParameterTypes().length == 0 && cm.getReturnType() == String.class
                                && cm.getName().toLowerCase().contains("formatted")) {
                            Object s = cm.invoke(comp);
                            if (s instanceof String && !((String) s).isEmpty()) return (String) s;
                        }
                    }
                }
            }
            if (entityGetNameMethod != null) {
                Object s = entityGetNameMethod.invoke(ent);
                if (s instanceof String) return (String) s;
            }
        } catch (Throwable ignored) {}
        return "";
    }

    private static Object readDataTrackerValue(Object ent, int dataId) {
        ensureEntityFields(ent);
        if (ent == null || dataTrackerField == null) return null;
        try {
            Object tracker = dataTrackerField.get(ent);
            if (tracker == null) return null;
            if (trackerMapField == null) {
                for (Field f : tracker.getClass().getDeclaredFields()) {
                    if (!Modifier.isStatic(f.getModifiers()) && Map.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        Object mv = f.get(tracker);
                        if (mv instanceof Map && !((Map<?, ?>) mv).isEmpty()) {
                            Object firstKey = ((Map<?, ?>) mv).keySet().iterator().next();
                            if (firstKey instanceof Integer) {
                                trackerMapField = f;
                                break;
                            }
                        }
                    }
                }
            }
            if (trackerMapField == null) return null;
            Map<?, ?> map = (Map<?, ?>) trackerMapField.get(tracker);
            if (map == null) return null;
            Object entry = map.get(Integer.valueOf(dataId));
            if (entry == null) return null;
            if (watchableValField == null) {
                for (Field ef : entry.getClass().getDeclaredFields()) {
                    if (!Modifier.isStatic(ef.getModifiers()) && ef.getType() == Object.class) {
                        ef.setAccessible(true);
                        watchableValField = ef;
                        break;
                    }
                }
            }
            return (watchableValField != null) ? watchableValField.get(entry) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void ensureEntityFields(Object sampleEntity) {
        if (entityFieldsSearched || sampleEntity == null) return;
        entityFieldsSearched = true;
        Class<?> cls = sampleEntity.getClass();
        Class<?> root = cls;
        while (cls != null && cls != Object.class && !cls.getName().startsWith("java.")) {
            root = cls;
            cls = cls.getSuperclass();
        }
        entityRootClass = root;
        try {
            Field[] fields = root.getDeclaredFields();
            Field[] doubles = new Field[fields.length];
            int dCount = 0;

            for (int i = 0; i < fields.length; i++) {
                Field f = fields[i];
                if (Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true);
                if (f.getType() == double.class) {
                    doubles[dCount++] = f;
                } else if (f.getType() == float.class && widthField == null && i + 1 < fields.length) {
                    Field next = fields[i + 1];
                    if (!Modifier.isStatic(next.getModifiers()) && next.getType() == float.class) {
                        next.setAccessible(true);
                        float v1 = f.getFloat(sampleEntity);
                        float v2 = next.getFloat(sampleEntity);
                        if (v1 >= 0.50F && v1 <= 0.70F && v2 >= 1.50F && v2 <= 1.95F) {
                            widthField = f;
                            heightField = next;
                        }
                    }
                } else if (!f.getType().isPrimitive() && !f.getType().isArray() && !f.getType().getName().startsWith("java.")) {
                    Object obj = f.get(sampleEntity);
                    if (obj != null && dataTrackerField == null) {
                        for (Field df : obj.getClass().getDeclaredFields()) {
                            if (!Modifier.isStatic(df.getModifiers()) && Map.class.isAssignableFrom(df.getType())) {
                                df.setAccessible(true);
                                Object mv = df.get(obj);
                                if (mv instanceof Map && ((Map<?, ?>) mv).containsKey(Integer.valueOf(0))) {
                                    dataTrackerField = f;
                                    trackerMapField = df;
                                    break;
                                }
                            }
                        }
                    }
                }
            }
            if (dCount >= 6) {
                prevXField = doubles[0];
                prevYField = doubles[1];
                prevZField = doubles[2];
                curXField = doubles[3];
                curYField = doubles[4];
                curZField = doubles[5];
            }
        } catch (Throwable ignored) {}
    }

    // ---------- Shared 3D Drawing Helpers ----------

    public static void drawBoxWireframe3D(
            double x0, double y0, double z0,
            double x1, double y1, double z1,
            float lineWidth, int argb, boolean throughWalls
    ) {
        if (((argb >>> 24) & 0xFF) <= 2) return;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LINE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_LINE_SMOOTH);
            if (throughWalls) {
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL11.glDepthMask(false);
            } else {
                GL11.glEnable(GL11.GL_DEPTH_TEST);
            }
            GL11.glLineWidth(Math.max(1.0F, lineWidth));
            SlateGlState.setColor(argb);

            GL11.glBegin(GL11.GL_LINES);
            // Bottom
            GL11.glVertex3d(x0, y0, z0); GL11.glVertex3d(x1, y0, z0);
            GL11.glVertex3d(x1, y0, z0); GL11.glVertex3d(x1, y0, z1);
            GL11.glVertex3d(x1, y0, z1); GL11.glVertex3d(x0, y0, z1);
            GL11.glVertex3d(x0, y0, z1); GL11.glVertex3d(x0, y0, z0);
            // Top
            GL11.glVertex3d(x0, y1, z0); GL11.glVertex3d(x1, y1, z0);
            GL11.glVertex3d(x1, y1, z0); GL11.glVertex3d(x1, y1, z1);
            GL11.glVertex3d(x1, y1, z1); GL11.glVertex3d(x0, y1, z1);
            GL11.glVertex3d(x0, y1, z1); GL11.glVertex3d(x0, y1, z0);
            // Pillars
            GL11.glVertex3d(x0, y0, z0); GL11.glVertex3d(x0, y1, z0);
            GL11.glVertex3d(x1, y0, z0); GL11.glVertex3d(x1, y1, z0);
            GL11.glVertex3d(x1, y0, z1); GL11.glVertex3d(x1, y1, z1);
            GL11.glVertex3d(x0, y0, z1); GL11.glVertex3d(x0, y1, z1);
            GL11.glEnd();
        } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopAttrib();
        }
    }

    public static void drawBoxFilled3D(
            double x0, double y0, double z0,
            double x1, double y1, double z1,
            int argb, boolean throughWalls
    ) {
        if (((argb >>> 24) & 0xFF) <= 2) return;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDepthMask(false);
            if (throughWalls) GL11.glDisable(GL11.GL_DEPTH_TEST);
            else GL11.glEnable(GL11.GL_DEPTH_TEST);

            SlateGlState.setColor(argb);
            GL11.glBegin(GL11.GL_QUADS);
            // Bottom & Top
            GL11.glVertex3d(x0, y0, z0); GL11.glVertex3d(x1, y0, z0); GL11.glVertex3d(x1, y0, z1); GL11.glVertex3d(x0, y0, z1);
            GL11.glVertex3d(x0, y1, z0); GL11.glVertex3d(x0, y1, z1); GL11.glVertex3d(x1, y1, z1); GL11.glVertex3d(x1, y1, z0);
            // North & South
            GL11.glVertex3d(x0, y0, z0); GL11.glVertex3d(x0, y1, z0); GL11.glVertex3d(x1, y1, z0); GL11.glVertex3d(x1, y0, z0);
            GL11.glVertex3d(x0, y0, z1); GL11.glVertex3d(x1, y0, z1); GL11.glVertex3d(x1, y1, z1); GL11.glVertex3d(x0, y1, z1);
            // West & East
            GL11.glVertex3d(x0, y0, z0); GL11.glVertex3d(x0, y0, z1); GL11.glVertex3d(x0, y1, z1); GL11.glVertex3d(x0, y1, z0);
            GL11.glVertex3d(x1, y0, z0); GL11.glVertex3d(x1, y1, z0); GL11.glVertex3d(x1, y1, z1); GL11.glVertex3d(x1, y0, z1);
            GL11.glEnd();
        } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopAttrib();
        }
    }

    public static void drawBoxGlow3D(
            double x0, double y0, double z0,
            double x1, double y1, double z1,
            int rgb, int layers, int opacityPct, boolean throughWalls
    ) {
        if (opacityPct <= 0 || layers <= 0) return;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            GL11.glDepthMask(false);
            if (throughWalls) GL11.glDisable(GL11.GL_DEPTH_TEST);
            else GL11.glEnable(GL11.GL_DEPTH_TEST);

            float baseA = (opacityPct / 100.0F) * 0.22F;
            for (int i = 1; i <= layers; i++) {
                double pad = i * 0.032D;
                float a = baseA / i;
                int argb = (Math.min(255, Math.round(a * 255.0F)) << 24) | (rgb & 0xFFFFFF);
                SlateGlState.setColor(argb);
                double px0 = x0 - pad, py0 = y0 - pad * 0.5D, pz0 = z0 - pad;
                double px1 = x1 + pad, py1 = y1 + pad * 0.5D, pz1 = z1 + pad;
                GL11.glBegin(GL11.GL_QUADS);
                GL11.glVertex3d(px0, py0, pz0); GL11.glVertex3d(px0, py1, pz0); GL11.glVertex3d(px1, py1, pz0); GL11.glVertex3d(px1, py0, pz0);
                GL11.glVertex3d(px0, py0, pz1); GL11.glVertex3d(px1, py0, pz1); GL11.glVertex3d(px1, py1, pz1); GL11.glVertex3d(px0, py1, pz1);
                GL11.glVertex3d(px0, py0, pz0); GL11.glVertex3d(px0, py0, pz1); GL11.glVertex3d(px0, py1, pz1); GL11.glVertex3d(px0, py1, pz0);
                GL11.glVertex3d(px1, py0, pz0); GL11.glVertex3d(px1, py1, pz0); GL11.glVertex3d(px1, py1, pz1); GL11.glVertex3d(px1, py0, pz1);
                GL11.glEnd();
            }
        } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopAttrib();
        }
    }
}
