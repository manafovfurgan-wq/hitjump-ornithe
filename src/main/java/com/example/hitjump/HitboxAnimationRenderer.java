package com.example.hitjump;

import org.lwjgl.opengl.GL11;

import java.awt.Color;
import java.util.Map;
import java.util.WeakHashMap;

public class HitboxAnimationRenderer {
    private static final Map<Object, Long> FIRST_SEEN_MS = new WeakHashMap<Object, Long>();

    public static void renderEntityAura(
            Object entity,
            double minX, double minY, double minZ,
            double maxX, double maxY, double maxZ,
            HitJumpConfig config
    ) {
        if (config == null || !config.hitboxAnimEnabled || config.hitboxAnimOpacity <= 0) {
            return;
        }

        long now = System.currentTimeMillis();
        float ease = 1.0F;
        if (config.hitboxAnimFadeIn && config.hitboxAnimEaseInMs > 0) {
            Long seen = FIRST_SEEN_MS.get(entity);
            if (seen == null) {
                seen = Long.valueOf(now);
                FIRST_SEEN_MS.put(entity, seen);
            }
            float t = (now - seen.longValue()) / (float) config.hitboxAnimEaseInMs;
            if (t < 1.0F) {
                float c = Math.max(0.0F, t);
                ease = 1.0F - (1.0F - c) * (1.0F - c);
            }
        }

        float baseAlpha = (config.hitboxAnimOpacity / 100.0F) * ease;
        if (baseAlpha <= 0.01F) return;

        double cx = (minX + maxX) * 0.5D;
        double cz = (minZ + maxZ) * 0.5D;
        double halfW = Math.max(0.28D, (maxX - minX) * 0.5D);
        double height = Math.max(0.5D, maxY - minY);
        double pad = config.hitboxAnimRadiusPad / 100.0D;
        double radius = halfW + 0.14D + pad;

        double speed = config.hitboxAnimSpeed / 100.0D;
        double timeSec = (now % 100000L) / 1000.0D * speed;
        float lineWidth = Math.max(1.0F, config.hitboxAnimLineWidth / 10.0F);
        int staticRgb = config.hitboxAnimColor & 0xFFFFFF;
        boolean chroma = config.hitboxAnimChroma;

        if (config.worldGlowEnabled && config.worldGlowOpacity > 0 && config.hitboxAnimStyle != 0) {
            double sweepY = minY + ((Math.sin(timeSec * 2.2D) * 0.5D + 0.5D) * height);
            GlowHelper.drawBoxGlow3D(
                    cx - radius, sweepY - 0.04D, cz - radius,
                    cx + radius, sweepY + 0.04D, cz + radius,
                    resolveColor(staticRgb, chroma, 0.0F),
                    Math.min(3, config.worldGlowStrength),
                    Math.round(config.worldGlowOpacity * ease)
            );
        }

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LINE_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_LINE_SMOOTH);
            GL11.glLineWidth(lineWidth);

            switch (config.hitboxAnimStyle) {
                case 0: // Target Ring (sweeping vertical ring)
                    drawRing(cx, minY + ((Math.sin(timeSec * 2.4D) * 0.5D + 0.5D) * height), cz,
                            radius * (0.92F + 0.12F * ease), 36, staticRgb, chroma, 0.0F, baseAlpha);
                    break;
                case 1: // Orbiting Halo
                    drawRing(cx, minY + height + 0.24D + Math.sin(timeSec * 3.0D) * 0.06D, cz,
                            radius * 0.72D, 32, staticRgb, chroma, 0.0F, baseAlpha);
                    break;
                case 2: // Double Helix
                    drawHelixStrand(cx, minY, cz, radius * 1.05D, height, timeSec * 2.6D, 0.0D, staticRgb, chroma, baseAlpha);
                    drawHelixStrand(cx, minY, cz, radius * 1.05D, height, timeSec * 2.6D, Math.PI, staticRgb, chroma, baseAlpha);
                    break;
                case 3: // Lock Brackets
                    drawLockBrackets(cx, minY, cz, radius * 1.08D, height, timeSec * 1.8D, staticRgb, chroma, baseAlpha);
                    break;
                case 4: // Vortex Rings
                    for (int rIdx = 0; rIdx < 3; rIdx++) {
                        double frac = ((timeSec * 0.65D + rIdx / 3.0D) % 1.0D);
                        drawRing(cx, minY + frac * height, cz, radius * (1.18D - frac * 0.35D),
                                28, staticRgb, chroma, (float) rIdx * 0.25F, baseAlpha * (1.0F - (float) frac * 0.4F));
                    }
                    break;
                case 5: // Radar Sweep
                    drawRadarSweep(cx, minY + height * 0.5D, cz, radius * 1.15D, timeSec * 3.4D, staticRgb, chroma, baseAlpha);
                    break;
                case 6: // Orbital Cubes (3 orbiting satellites)
                    for (int k = 0; k < 3; k++) {
                        double ang = timeSec * 2.5D + (Math.PI * 2.0D * k) / 3.0D;
                        double ox = cx + Math.cos(ang) * radius * 1.12D;
                        double oz = cz + Math.sin(ang) * radius * 1.12D;
                        double oy = minY + height * (0.35D + 0.30D * Math.sin(timeSec * 3.0D + k));
                        drawMiniCube(ox, oy, oz, 0.11D, staticRgb, chroma, k * 0.3F, baseAlpha);
                    }
                    break;
                case 7: // Crystal Cage (rotating octahedral frame)
                    drawCrystalCage(cx, minY + height * 0.5D, cz, radius * 1.12D, height * 0.52D,
                            timeSec * 1.9D, staticRgb, chroma, baseAlpha);
                    break;
                case 8: // Shockwave (expanding pulse rings at feet)
                default:
                    for (int w = 0; w < 2; w++) {
                        double p = ((timeSec * 0.9D + w * 0.5D) % 1.0D);
                        drawRing(cx, minY + 0.04D, cz, radius * (0.65D + p * 0.95D),
                                32, staticRgb, chroma, (float) w * 0.4F, baseAlpha * (1.0F - (float) p * 0.75F));
                    }
                    break;
            }
        } finally {
            GL11.glDisable(GL11.GL_LINE_SMOOTH);
            GL11.glPopAttrib();
        }
    }

    private static void drawRing(double cx, double y, double cz, double rad, int segs,
                                 int staticRgb, boolean chroma, float hueShift, float alpha) {
        GL11.glBegin(GL11.GL_LINE_LOOP);
        for (int i = 0; i < segs; i++) {
            float ratio = i / (float) segs;
            int rgb = resolveColor(staticRgb, chroma, ratio + hueShift);
            GL11.glColor4f(((rgb >> 16) & 0xFF) / 255.0F, ((rgb >> 8) & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F, alpha);
            double ang = (Math.PI * 2.0D * i) / segs;
            GL11.glVertex3d(cx + Math.cos(ang) * rad, y, cz + Math.sin(ang) * rad);
        }
        GL11.glEnd();
    }

    private static void drawHelixStrand(double cx, double minY, double cz, double rad, double height,
                                         double phase, double offset, int staticRgb, boolean chroma, float alpha) {
        int steps = 28;
        GL11.glBegin(GL11.GL_LINE_STRIP);
        for (int i = 0; i <= steps; i++) {
            float frac = i / (float) steps;
            int rgb = resolveColor(staticRgb, chroma, frac);
            GL11.glColor4f(((rgb >> 16) & 0xFF) / 255.0F, ((rgb >> 8) & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F, alpha);
            double ang = phase + offset + frac * Math.PI * 4.0D;
            GL11.glVertex3d(cx + Math.cos(ang) * rad, minY + frac * height, cz + Math.sin(ang) * rad);
        }
        GL11.glEnd();
    }

    private static void drawLockBrackets(double cx, double minY, double cz, double rad, double height,
                                         double yaw, int staticRgb, boolean chroma, float alpha) {
        int rgb = resolveColor(staticRgb, chroma, 0.0F);
        GL11.glColor4f(((rgb >> 16) & 0xFF) / 255.0F, ((rgb >> 8) & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F, alpha);
        double yBot = minY + 0.12D, yTop = minY + height - 0.12D, arm = Math.min(0.28D, height * 0.20D);
        for (int c = 0; c < 4; c++) {
            double ang = yaw + (Math.PI * 0.5D * c);
            double vx = cx + Math.cos(ang) * rad, vz = cz + Math.sin(ang) * rad;
            double tx = -Math.sin(ang) * 0.20D, tz = Math.cos(ang) * 0.20D;
            GL11.glBegin(GL11.GL_LINE_STRIP);
            GL11.glVertex3d(vx + tx, yBot, vz + tz); GL11.glVertex3d(vx, yBot, vz); GL11.glVertex3d(vx, yBot + arm, vz);
            GL11.glEnd();
            GL11.glBegin(GL11.GL_LINE_STRIP);
            GL11.glVertex3d(vx + tx, yTop, vz + tz); GL11.glVertex3d(vx, yTop, vz); GL11.glVertex3d(vx, yTop - arm, vz);
            GL11.glEnd();
        }
    }

    private static void drawRadarSweep(double cx, double y, double cz, double rad, double angle,
                                       int staticRgb, boolean chroma, float alpha) {
        drawRing(cx, y, cz, rad, 32, staticRgb, chroma, 0.0F, alpha * 0.55F);
        int rgb = resolveColor(staticRgb, chroma, 0.15F);
        GL11.glColor4f(((rgb >> 16) & 0xFF) / 255.0F, ((rgb >> 8) & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F, alpha);
        GL11.glBegin(GL11.GL_LINES);
        GL11.glVertex3d(cx, y, cz);
        GL11.glVertex3d(cx + Math.cos(angle) * rad, y, cz + Math.sin(angle) * rad);
        GL11.glEnd();
    }

    private static void drawMiniCube(double x, double y, double z, double h, int staticRgb, boolean chroma, float shift, float alpha) {
        int rgb = resolveColor(staticRgb, chroma, shift);
        GL11.glColor4f(((rgb >> 16) & 0xFF) / 255.0F, ((rgb >> 8) & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F, alpha);
        double x0 = x - h, y0 = y - h, z0 = z - h, x1 = x + h, y1 = y + h, z1 = z + h;
        GL11.glBegin(GL11.GL_LINES);
        GL11.glVertex3d(x0, y0, z0); GL11.glVertex3d(x1, y0, z0);
        GL11.glVertex3d(x1, y0, z0); GL11.glVertex3d(x1, y0, z1);
        GL11.glVertex3d(x1, y0, z1); GL11.glVertex3d(x0, y0, z1);
        GL11.glVertex3d(x0, y0, z1); GL11.glVertex3d(x0, y0, z0);
        GL11.glVertex3d(x0, y1, z0); GL11.glVertex3d(x1, y1, z0);
        GL11.glVertex3d(x1, y1, z0); GL11.glVertex3d(x1, y1, z1);
        GL11.glVertex3d(x1, y1, z1); GL11.glVertex3d(x0, y1, z1);
        GL11.glVertex3d(x0, y1, z1); GL11.glVertex3d(x0, y1, z0);
        GL11.glVertex3d(x0, y0, z0); GL11.glVertex3d(x0, y1, z0);
        GL11.glVertex3d(x1, y0, z0); GL11.glVertex3d(x1, y1, z0);
        GL11.glVertex3d(x1, y0, z1); GL11.glVertex3d(x1, y1, z1);
        GL11.glVertex3d(x0, y0, z1); GL11.glVertex3d(x0, y1, z1);
        GL11.glEnd();
    }

    private static void drawCrystalCage(double cx, double cy, double cz, double rad, double halfH,
                                         double rot, int staticRgb, boolean chroma, float alpha) {
        double[] vx = new double[4], vz = new double[4];
        for (int i = 0; i < 4; i++) {
            double a = rot + (Math.PI * 0.5D * i);
            vx[i] = cx + Math.cos(a) * rad;
            vz[i] = cz + Math.sin(a) * rad;
        }
        double topY = cy + halfH, botY = cy - halfH;
        GL11.glBegin(GL11.GL_LINES);
        for (int i = 0; i < 4; i++) {
            int nx = (i + 1) % 4;
            int rgb = resolveColor(staticRgb, chroma, i * 0.25F);
            GL11.glColor4f(((rgb >> 16) & 0xFF) / 255.0F, ((rgb >> 8) & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F, alpha);
            GL11.glVertex3d(vx[i], cy, vz[i]); GL11.glVertex3d(vx[nx], cy, vz[nx]);
            GL11.glVertex3d(vx[i], cy, vz[i]); GL11.glVertex3d(cx, topY, cz);
            GL11.glVertex3d(vx[i], cy, vz[i]); GL11.glVertex3d(cx, botY, cz);
        }
        GL11.glEnd();
    }

    private static int resolveColor(int staticRgb, boolean chroma, float offset) {
        if (!chroma) return staticRgb;
        float base = (System.currentTimeMillis() % 3600L) / 3600.0F;
        float hue = (base + offset) - (float) Math.floor(base + offset);
        return Color.HSBtoRGB(hue, 0.78F, 1.0F) & 0xFFFFFF;
    }
}
