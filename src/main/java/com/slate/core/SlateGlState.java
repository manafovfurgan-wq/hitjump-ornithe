package com.slate.core;

import org.lwjgl.opengl.GL11;

public class SlateGlState {

    public static void push2D() {
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    public static void pop2D() {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glPopMatrix();
        GL11.glPopAttrib();
    }

    public static void push3D() {
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glEnable(GL11.GL_LINE_SMOOTH);
        GL11.glHint(GL11.GL_LINE_SMOOTH_HINT, GL11.GL_NICEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    public static void pop3D() {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glPopMatrix();
        GL11.glPopAttrib();
    }

    public static void setColor(int argb) {
        float a = ((argb >>> 24) & 0xFF) / 255.0F;
        float r = ((argb >>> 16) & 0xFF) / 255.0F;
        float g = ((argb >>> 8) & 0xFF) / 255.0F;
        float b = (argb & 0xFF) / 255.0F;
        GL11.glColor4f(r, g, b, a);
    }

    public static int withAlpha(int rgb, int alpha0to255) {
        int a = Math.max(0, Math.min(255, alpha0to255));
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    public static void drawRect(double x, double y, double w, double h, int argb) {
        if (w <= 0.0D || h <= 0.0D) return;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        setColor(argb);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2d(x, y + h);
        GL11.glVertex2d(x + w, y + h);
        GL11.glVertex2d(x + w, y);
        GL11.glVertex2d(x, y);
        GL11.glEnd();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }

    public static void drawRoundedRect(double x, double y, double w, double h, double radius, int argb) {
        if (w <= 0.0D || h <= 0.0D) return;
        double r = Math.max(0.0D, Math.min(radius, Math.min(w, h) * 0.5D));
        if (r < 0.5D) {
            drawRect(x, y, w, h, argb);
            return;
        }
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        setColor(argb);

        int segs = 10;
        GL11.glBegin(GL11.GL_POLYGON);
        // Top-right corner
        addArc(x + w - r, y + r, r, -Math.PI * 0.5D, 0.0D, segs);
        // Bottom-right corner
        addArc(x + w - r, y + h - r, r, 0.0D, Math.PI * 0.5D, segs);
        // Bottom-left corner
        addArc(x + r, y + h - r, r, Math.PI * 0.5D, Math.PI, segs);
        // Top-left corner
        addArc(x + r, y + r, r, Math.PI, Math.PI * 1.5D, segs);
        GL11.glEnd();

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }

    public static void drawRoundedOutline(double x, double y, double w, double h, double radius, float thickness, int argb) {
        if (w <= 0.0D || h <= 0.0D) return;
        double r = Math.max(0.0D, Math.min(radius, Math.min(w, h) * 0.5D));
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glEnable(GL11.GL_LINE_SMOOTH);
        GL11.glLineWidth(Math.max(1.0F, thickness));
        setColor(argb);

        int segs = 10;
        GL11.glBegin(GL11.GL_LINE_LOOP);
        addArc(x + w - r, y + r, r, -Math.PI * 0.5D, 0.0D, segs);
        addArc(x + w - r, y + h - r, r, 0.0D, Math.PI * 0.5D, segs);
        addArc(x + r, y + h - r, r, Math.PI * 0.5D, Math.PI, segs);
        addArc(x + r, y + r, r, Math.PI, Math.PI * 1.5D, segs);
        GL11.glEnd();

        GL11.glDisable(GL11.GL_LINE_SMOOTH);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }

    public static void drawGradientRectH(double x, double y, double w, double h, int leftArgb, int rightArgb) {
        if (w <= 0.0D || h <= 0.0D) return;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glShadeModel(GL11.GL_SMOOTH);

        GL11.glBegin(GL11.GL_QUADS);
        setColor(leftArgb);
        GL11.glVertex2d(x, y + h);
        setColor(rightArgb);
        GL11.glVertex2d(x + w, y + h);
        GL11.glVertex2d(x + w, y);
        setColor(leftArgb);
        GL11.glVertex2d(x, y);
        GL11.glEnd();

        GL11.glShadeModel(GL11.GL_FLAT);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }

    private static void addArc(double cx, double cy, double r, double startRad, double endRad, int steps) {
        for (int i = 0; i <= steps; i++) {
            double ang = startRad + (endRad - startRad) * (i / (double) steps);
            GL11.glVertex2d(cx + Math.cos(ang) * r, cy + Math.sin(ang) * r);
        }
    }
}
