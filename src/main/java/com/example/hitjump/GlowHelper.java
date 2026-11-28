package com.example.hitjump;

import org.lwjgl.opengl.GL11;

public class GlowHelper {
    /**
     * Lightweight multi-pass additive bloom around a 2D HUD rectangle (144+ FPS safe, no FBO shaders).
     * strength: 1..5, opacityPct: 0..100
     */
    public static void drawHudPanelGlow(float x0, float y0, float x1, float y1, int rgb, int strength, int opacityPct) {
        if (strength <= 0 || opacityPct <= 0) {
            return;
        }
        int passes = Math.min(5, Math.max(1, strength));
        float baseAlpha = (Math.min(100, opacityPct) / 100.0F) * 0.24F;
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);

            for (int p = 1; p <= passes; p++) {
                float expand = p * 1.75F;
                float falloff = (passes - p + 1.0F) / (passes + 0.5F);
                float a = baseAlpha * falloff;
                if (a <= 0.004F) continue;

                GL11.glColor4f(r, g, b, a);
                GL11.glBegin(GL11.GL_QUADS);
                GL11.glVertex2f(x0 - expand, y0 - expand);
                GL11.glVertex2f(x0 - expand, y1 + expand);
                GL11.glVertex2f(x1 + expand, y1 + expand);
                GL11.glVertex2f(x1 + expand, y0 - expand);
                GL11.glEnd();
            }
        } finally {
            GL11.glPopAttrib();
        }
    }

    /**
     * Soft additive circular halo used behind Focus Arrows and HUD icons.
     */
    public static void drawHudCircleGlow(float cx, float cy, float radius, int rgb, int strength, int opacityPct) {
        if (strength <= 0 || opacityPct <= 0 || radius <= 0.5F) {
            return;
        }
        int passes = Math.min(4, Math.max(1, strength));
        float baseAlpha = (Math.min(100, opacityPct) / 100.0F) * 0.22F;
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        int segs = 18;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);

            for (int p = 1; p <= passes; p++) {
                float rad = radius + p * 1.9F;
                float a = baseAlpha * ((passes - p + 1.0F) / (passes + 0.6F));
                GL11.glBegin(GL11.GL_TRIANGLE_FAN);
                GL11.glColor4f(r, g, b, a);
                GL11.glVertex2f(cx, cy);
                GL11.glColor4f(r, g, b, 0.0F);
                for (int i = 0; i <= segs; i++) {
                    double ang = (Math.PI * 2.0D * i) / segs;
                    GL11.glVertex2f(cx + (float) Math.cos(ang) * rad, cy + (float) Math.sin(ang) * rad);
                }
                GL11.glEnd();
            }
        } finally {
            GL11.glPopAttrib();
        }
    }

    /**
     * Soft multi-pass additive wireframe glow for 3D hitboxes, block outlines, and visual boxes.
     */
    public static void drawBoxGlow3D(
            double minX, double minY, double minZ,
            double maxX, double maxY, double maxZ,
            int rgb, int strength, int opacityPct
    ) {
        if (strength <= 0 || opacityPct <= 0) {
            return;
        }
        int passes = Math.min(4, Math.max(1, strength));
        float baseAlpha = (Math.min(100, opacityPct) / 100.0F) * 0.30F;
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LINE_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            GL11.glEnable(GL11.GL_LINE_SMOOTH);

            for (int p = 1; p <= passes; p++) {
                double pad = p * 0.008D;
                float lw = 1.8F + p * 1.4F;
                float a = baseAlpha * ((passes - p + 1.0F) / (passes + 0.5F));
                GL11.glLineWidth(lw);
                GL11.glColor4f(r, g, b, a);

                double x0 = minX - pad, y0 = minY - pad, z0 = minZ - pad;
                double x1 = maxX + pad, y1 = maxY + pad, z1 = maxZ + pad;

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
        } finally {
            GL11.glPopAttrib();
        }
    }
}
