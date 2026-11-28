package com.example.hitjump;

import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;

import java.awt.Color;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public class BowVisualsRenderer {
    private static final Map<Object, List<double[]>> ARROW_TRAILS = new WeakHashMap<Object, List<double[]>>();
    private static final Map<String, List<double[]>> FALLBACK_TRAILS = new HashMap<String, List<double[]>>();

    private static boolean invSearched = false;
    private static Field playerInvField = null;
    private static Field invMainField = null;
    private static Field invSelectedField = null;
    private static Field itemInUseField = null;
    private static Field itemInUseCountField = null;

    private static boolean raySearched = false;
    private static Method rayTraceMethod = null;
    private static Constructor<?> vec3Ctor = null;
    private static Field hitTypeField = null;

    private static boolean arrowChecked = false;
    private static Class<?> arrowClass = null;

    public static void render(
            Minecraft client, HitJumpConfig c, float tickDelta,
            double camX, double camY, double camZ,
            float viewYaw, float viewPitch
    ) {
        if (client == null || client.player == null || client.world == null) return;
        if (!c.bowTrajectoryEnabled && !c.bowTrailsEnabled) return;

        ensurePlayerBowFields(client.player);

        if (c.bowTrajectoryEnabled) {
            renderBowTrajectory(client, c, tickDelta, camX, camY, camZ, viewYaw, viewPitch);
        }
        if (c.bowTrailsEnabled) {
            renderArrowTrails(client, c, tickDelta, camX, camY, camZ);
        }
    }

    private static void renderBowTrajectory(
            Minecraft client, HitJumpConfig c, float tickDelta,
            double camX, double camY, double camZ,
            float viewYaw, float viewPitch
    ) {
        Object[] main = getMainArray(client.player);
        if (main == null || invSelectedField == null) return;

        int sel = 0;
        try { sel = invSelectedField.getInt(client.player == null ? null : playerInvField.get(client.player)); }
        catch (Throwable ignored) { return; }

        if (sel < 0 || sel >= main.length) return;
        Object held = main[sel];
        if (held == null || !held.toString().toLowerCase().contains("item.bow")) return;

        int useCount = getUseCount(client.player);
        if (useCount <= 0) return;

        int chargeTicks = Math.max(1, 72000 - useCount);
        float pull = Math.min(1.0F, ((chargeTicks - tickDelta) / 20.0F));
        pull = (pull * pull + pull * 2.0F) / 3.0F;
        if (pull < 0.1F) pull = 0.1F;
        double speed = pull * 3.0D;

        double yawRad = Math.toRadians(viewYaw);
        double pitchRad = Math.toRadians(viewPitch);

        double posX = camX - Math.cos(yawRad) * 0.16D;
        double posY = camY + 1.52D;
        double posZ = camZ - Math.sin(yawRad) * 0.16D;

        double velX = -Math.sin(yawRad) * Math.cos(pitchRad) * speed;
        double velY = -Math.sin(pitchRad) * speed;
        double velZ = Math.cos(yawRad) * Math.cos(pitchRad) * speed;

        double grav = 0.05D;
        double drag = 0.99D;

        List<double[]> pts = new ArrayList<double[]>(64);
        pts.add(new double[]{posX - camX, posY - camY, posZ - camZ});

        double[] hitPoint = null;
        for (int step = 0; step < 56; step++) {
            double nextX = posX + velX;
            double nextY = posY + velY;
            double nextZ = posZ + velZ;

            if (isSegmentBlocked(client.world, posX, posY, posZ, nextX, nextY, nextZ)) {
                hitPoint = new double[]{(posX + nextX) * 0.5D - camX, (posY + nextY) * 0.5D - camY, (posZ + nextZ) * 0.5D - camZ};
                pts.add(hitPoint);
                break;
            }

            posX = nextX;
            posY = nextY;
            posZ = nextZ;
            velX *= drag;
            velY = velY * drag - grav;
            velZ *= drag;
            pts.add(new double[]{posX - camX, posY - camY, posZ - camZ});
            if (posY < 0.0D) break;
        }

        if (pts.size() < 2) return;

        float alpha = Math.max(0.25F, c.bowTrailOpacity / 100.0F);
        int baseRgb = c.bowTrailColor & 0xFFFFFF;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LINE_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_LINE_SMOOTH);
            GL11.glLineWidth(2.2F);

            GL11.glBegin(GL11.GL_LINE_STRIP);
            for (int i = 0; i < pts.size(); i++) {
                int rgb = resolveTrailColor(baseRgb, c.bowTrailChroma, i);
                float r = ((rgb >> 16) & 0xFF) / 255.0F;
                float g = ((rgb >> 8) & 0xFF) / 255.0F;
                float b = (rgb & 0xFF) / 255.0F;
                float fade = alpha * (1.0F - (i / (float) pts.size()) * 0.45F);
                GL11.glColor4f(r, g, b, fade);
                double[] p = pts.get(i);
                GL11.glVertex3d(p[0], p[1], p[2]);
            }
            GL11.glEnd();

            if (hitPoint != null) {
                int hRgb = resolveTrailColor(baseRgb, c.bowTrailChroma, pts.size());
                float hr = ((hRgb >> 16) & 0xFF) / 255.0F;
                float hg = ((hRgb >> 8) & 0xFF) / 255.0F;
                float hb = (hRgb & 0xFF) / 255.0F;
                double rad = 0.36D;
                int segs = 20;
                GL11.glLineWidth(2.4F);
                GL11.glColor4f(hr, hg, hb, Math.min(1.0F, alpha + 0.12F));
                GL11.glBegin(GL11.GL_LINE_LOOP);
                for (int s = 0; s < segs; s++) {
                    double a = (Math.PI * 2.0D * s) / segs;
                    GL11.glVertex3d(hitPoint[0] + Math.cos(a) * rad, hitPoint[1] + 0.02D, hitPoint[2] + Math.sin(a) * rad);
                }
                GL11.glEnd();
            }
        } finally {
            GL11.glDisable(GL11.GL_LINE_SMOOTH);
            GL11.glPopAttrib();
        }
    }

    private static void renderArrowTrails(
            Minecraft client, HitJumpConfig c, float tickDelta,
            double camX, double camY, double camZ
    ) {
        HitJumpMod.ensureEntityMotionFields(client.player);
        if (HitJumpMod.entityXField == null || HitJumpMod.entityPrevXField == null) return;

        List<?> ents = getEntities(client);
        if (ents == null || ents.isEmpty()) return;

        int maxPts = Math.max(8, c.bowTrailLength);
        float alpha = (c.bowTrailOpacity / 100.0F);
        if (alpha <= 0.01F) return;
        int baseRgb = c.bowTrailColor & 0xFFFFFF;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LINE_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_LINE_SMOOTH);

            for (int i = 0; i < ents.size(); i++) {
                Object ent = ents.get(i);
                if (ent == null || HitJumpMod.isEntityDead(ent) || !isArrowEntity(ent)) continue;

                double ax, ay, az;
                try {
                    double px = HitJumpMod.entityPrevXField.getDouble(ent);
                    double py = HitJumpMod.entityPrevYField.getDouble(ent);
                    double pz = HitJumpMod.entityPrevZField.getDouble(ent);
                    ax = px + (HitJumpMod.entityXField.getDouble(ent) - px) * tickDelta;
                    ay = py + (HitJumpMod.entityYField.getDouble(ent) - py) * tickDelta;
                    az = pz + (HitJumpMod.entityZField.getDouble(ent) - pz) * tickDelta;
                } catch (Throwable ignored) {
                    continue;
                }

                List<double[]> trail = ARROW_TRAILS.get(ent);
                if (trail == null) {
                    trail = new ArrayList<double[]>(maxPts + 2);
                    ARROW_TRAILS.put(ent, trail);
                }

                double[] head = new double[]{ax, ay, az};
                if (trail.isEmpty()) {
                    trail.add(head);
                } else {
                    double[] last = trail.get(trail.size() - 1);
                    double dx = head[0] - last[0], dy = head[1] - last[1], dz = head[2] - last[2];
                    if (dx * dx + dy * dy + dz * dz > 0.0009D) {
                        trail.add(head);
                        while (trail.size() > maxPts) {
                            trail.remove(0);
                        }
                    }
                }

                if (trail.size() < 2) continue;

                if (c.worldGlowEnabled && c.worldGlowOpacity > 0) {
                    GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
                    GL11.glLineWidth(4.2F);
                    double[] lastP = trail.get(trail.size() - 1);
                    double[] prevP = trail.get(Math.max(0, trail.size() - 3));
                    int gRgb = resolveTrailColor(baseRgb, c.bowTrailChroma, 0);
                    float gr = ((gRgb >> 16) & 0xFF) / 255.0F;
                    float gg = ((gRgb >> 8) & 0xFF) / 255.0F;
                    float gb = (gRgb & 0xFF) / 255.0F;
                    GL11.glColor4f(gr, gg, gb, (c.worldGlowOpacity / 100.0F) * 0.25F);
                    GL11.glBegin(GL11.GL_LINES);
                    GL11.glVertex3d(prevP[0] - camX, prevP[1] - camY, prevP[2] - camZ);
                    GL11.glVertex3d(lastP[0] - camX, lastP[1] - camY, lastP[2] - camZ);
                    GL11.glEnd();
                    GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                }

                for (int p = 1; p < trail.size(); p++) {
                    float ratio = p / (float) trail.size();
                    GL11.glLineWidth(1.0F + ratio * 2.4F);
                    int rgb = resolveTrailColor(baseRgb, c.bowTrailChroma, p);
                    float r = ((rgb >> 16) & 0xFF) / 255.0F;
                    float g = ((rgb >> 8) & 0xFF) / 255.0F;
                    float b = (rgb & 0xFF) / 255.0F;
                    GL11.glColor4f(r, g, b, alpha * ratio);
                    double[] a0 = trail.get(p - 1);
                    double[] a1 = trail.get(p);
                    GL11.glBegin(GL11.GL_LINES);
                    GL11.glVertex3d(a0[0] - camX, a0[1] - camY, a0[2] - camZ);
                    GL11.glVertex3d(a1[0] - camX, a1[1] - camY, a1[2] - camZ);
                    GL11.glEnd();
                }
            }
        } finally {
            GL11.glDisable(GL11.GL_LINE_SMOOTH);
            GL11.glPopAttrib();
        }
    }

    private static int resolveTrailColor(int baseRgb, boolean chroma, int index) {
        if (!chroma) return baseRgb & 0xFFFFFF;
        float base = (System.currentTimeMillis() % 4200L) / 4200.0F;
        float hue = base - (index * 0.035F);
        hue = hue - (float) Math.floor(hue);
        return Color.HSBtoRGB(hue, 0.75F, 1.0F) & 0xFFFFFF;
    }

    private static boolean isArrowEntity(Object ent) {
        if (ent == null) return false;
        Class<?> cls = ent.getClass();
        if (arrowChecked && arrowClass != null) return arrowClass.isAssignableFrom(cls);
        String n = cls.getName().toLowerCase();
        if (n.contains("arrow")) {
            arrowClass = cls;
            arrowChecked = true;
            return true;
        }
        return false;
    }

    private static boolean isSegmentBlocked(Object world, double x0, double y0, double z0, double x1, double y1, double z1) {
        ensureRay(world);
        if (rayTraceMethod == null || vec3Ctor == null) return false;
        try {
            Object v0 = vec3Ctor.newInstance(x0, y0, z0);
            Object v1 = vec3Ctor.newInstance(x1, y1, z1);
            Object hit = rayTraceMethod.invoke(world, v0, v1, Boolean.FALSE, Boolean.TRUE, Boolean.FALSE);
            if (hit == null) return false;
            if (hitTypeField != null) {
                Object t = hitTypeField.get(hit);
                if (t instanceof Enum && ((Enum<?>) t).ordinal() == 0) return false;
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void ensureRay(Object world) {
        if (raySearched || world == null) return;
        raySearched = true;
        try {
            for (Method m : world.getClass().getMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 5 && p[0] == p[1] && !p[0].isPrimitive() && !p[0].getName().startsWith("java.")
                        && p[2] == boolean.class && p[3] == boolean.class && p[4] == boolean.class
                        && m.getReturnType() != void.class) {
                    Constructor<?> ctor = p[0].getConstructor(double.class, double.class, double.class);
                    rayTraceMethod = m;
                    vec3Ctor = ctor;
                    for (Field f : m.getReturnType().getDeclaredFields()) {
                        if (f.getType().isEnum() && f.getType().getEnumConstants() != null && f.getType().getEnumConstants().length == 3) {
                            f.setAccessible(true);
                            hitTypeField = f;
                            break;
                        }
                    }
                    return;
                }
            }
        } catch (Throwable ignored) {}
    }

    private static int getUseCount(Object player) {
        if (itemInUseCountField == null || player == null) return 0;
        try {
            Object stack = (itemInUseField != null) ? itemInUseField.get(player) : null;
            if (stack == null) return 0;
            return itemInUseCountField.getInt(player);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static Object[] getMainArray(Object player) {
        if (playerInvField == null || invMainField == null || player == null) return null;
        try {
            Object inv = playerInvField.get(player);
            if (inv != null) {
                Object arr = invMainField.get(inv);
                if (arr instanceof Object[]) return (Object[]) arr;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static void ensurePlayerBowFields(Object player) {
        if (invSearched || player == null) return;
        invSearched = true;
        Class<?> pb = HitJumpMod.getPlayerBaseClass(player);
        if (pb == null) return;
        try {
            for (Field f : pb.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                Field[] ivs;
                try { ivs = f.getType().getDeclaredFields(); } catch (Throwable ignored) { continue; }
                for (int i = 0; i <= ivs.length - 4; i++) {
                    if (!Modifier.isStatic(ivs[i].getModifiers()) && ivs[i].getType().isArray()
                            && !Modifier.isStatic(ivs[i + 1].getModifiers()) && ivs[i + 1].getType().isArray()
                            && !Modifier.isStatic(ivs[i + 2].getModifiers()) && ivs[i + 2].getType() == int.class
                            && !Modifier.isStatic(ivs[i + 3].getModifiers()) && ivs[i + 3].getType() == pb) {
                        f.setAccessible(true);
                        ivs[i].setAccessible(true);
                        ivs[i + 2].setAccessible(true);
                        playerInvField = f;
                        invMainField = ivs[i];
                        invSelectedField = ivs[i + 2];
                        break;
                    }
                }
                if (playerInvField != null) break;
            }

            Class<?> stackCls = (invMainField != null && invMainField.getType().getComponentType() != null)
                    ? invMainField.getType().getComponentType() : null;
            if (stackCls != null) {
                for (Field f : pb.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) && f.getType() == stackCls) {
                        f.setAccessible(true);
                        itemInUseField = f;
                    } else if (!Modifier.isStatic(f.getModifiers()) && f.getType() == int.class) {
                        f.setAccessible(true);
                        itemInUseCountField = f;
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static List<?> getEntities(Minecraft client) {
        try {
            Class<?> wc = client.world.getClass();
            List<?> best = null;
            while (wc != null && wc != Object.class && !wc.getName().startsWith("java.")) {
                for (Field f : wc.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || !List.class.isAssignableFrom(f.getType())) continue;
                    f.setAccessible(true);
                    Object v = f.get(client.world);
                    if (v instanceof List) {
                        List<?> l = (List<?>) v;
                        if (l.contains(client.player) && (best == null || l.size() > best.size())) best = l;
                    }
                }
                wc = wc.getSuperclass();
            }
            return best;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
