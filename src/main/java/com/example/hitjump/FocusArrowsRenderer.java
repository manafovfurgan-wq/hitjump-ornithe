package com.example.hitjump;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

public class FocusArrowsRenderer {
    public static final int PRIO_LOW = 0;
    public static final int PRIO_NORMAL = 1;
    public static final int PRIO_HIGH = 2;
    public static final int PRIO_URGENT = 3;

    public static class FocusTarget {
        public final String moduleId;
        public int panelWidgetId;
        public int priority;
        public int count;
        public String label;
        public long createdAtMs;
        public long expiresAtMs;
        public long fadeOutStartMs;
        public boolean acknowledged;
        public boolean resolved;
        public float smoothAngle;
        public boolean angleInit;

        public FocusTarget(String moduleId, int panelWidgetId, int priority, int count, String label, long now, long ttlMs) {
            this.moduleId = moduleId;
            this.panelWidgetId = panelWidgetId;
            this.priority = priority;
            this.count = Math.max(1, count);
            this.label = label;
            this.createdAtMs = now;
            this.expiresAtMs = (ttlMs > 0L) ? (now + ttlMs) : Long.MAX_VALUE;
            this.fadeOutStartMs = 0L;
            this.acknowledged = false;
            this.resolved = false;
            this.smoothAngle = 0.0F;
            this.angleInit = false;
        }
    }

    private static final List<FocusTarget> activeTargets = new ArrayList<FocusTarget>();
    private static int selectedIndex = 0;
    private static boolean prevNextKey = false;
    private static boolean prevAckKey = false;
    private static boolean prevToggleKey = false;

    public static void pushTarget(String moduleId, int panelWidgetId, int priority, int count, String label, long ttlMs) {
        if (moduleId == null || panelWidgetId < 0 || panelWidgetId >= HudSuiteRenderer.WIDGET_COUNT) {
            return;
        }
        long now = System.currentTimeMillis();
        for (int i = 0; i < activeTargets.size(); i++) {
            FocusTarget t = activeTargets.get(i);
            if (moduleId.equals(t.moduleId)) {
                t.panelWidgetId = panelWidgetId;
                t.priority = Math.max(PRIO_LOW, Math.min(PRIO_URGENT, priority));
                t.count = Math.max(1, count);
                t.label = label;
                t.expiresAtMs = (ttlMs > 0L) ? (now + ttlMs) : Long.MAX_VALUE;
                t.fadeOutStartMs = 0L;
                t.acknowledged = false;
                t.resolved = false;
                return;
            }
        }
        activeTargets.add(new FocusTarget(moduleId, panelWidgetId, priority, count, label, now, ttlMs));
    }

    public static void resolveTarget(String moduleId) {
        long now = System.currentTimeMillis();
        for (int i = 0; i < activeTargets.size(); i++) {
            FocusTarget t = activeTargets.get(i);
            if (t.moduleId.equals(moduleId) && !t.resolved) {
                t.resolved = true;
                t.fadeOutStartMs = now;
            }
        }
    }

    public static void clearAll() {
        activeTargets.clear();
        selectedIndex = 0;
    }

    public static void pollKeybinds(HitJumpConfig c) {
        boolean nextDown = isKeySafe(c.focusArrowsNextKey);
        if (nextDown && !prevNextKey && !activeTargets.isEmpty()) {
            selectedIndex = (selectedIndex + 1) % activeTargets.size();
        }
        prevNextKey = nextDown;

        boolean ackDown = isKeySafe(c.focusArrowsAckKey);
        if (ackDown && !prevAckKey && !activeTargets.isEmpty()) {
            if (selectedIndex >= activeTargets.size()) selectedIndex = 0;
            FocusTarget t = activeTargets.get(selectedIndex);
            t.acknowledged = true;
            t.fadeOutStartMs = System.currentTimeMillis();
        }
        prevAckKey = ackDown;

        boolean togDown = isKeySafe(c.focusArrowsToggleKey);
        if (togDown && !prevToggleKey) {
            c.focusArrowsEnabled = !c.focusArrowsEnabled;
            HitJumpConfig.save();
        }
        prevToggleKey = togDown;
    }

    public static void render(HitJumpConfig c, int sw, int sh, boolean inCombat, boolean editorMode) {
        if (!c.focusArrowsEnabled && !editorMode) {
            return;
        }
        if (editorMode && !c.focusArrowsEnabled && !c.focusArrowsDemoPreview) {
            return;
        }

        long now = System.currentTimeMillis();
        List<FocusTarget> renderList = new ArrayList<FocusTarget>();

        if (c.focusArrowsDemoPreview || editorMode) {
            renderList.add(makeDemoTarget("neglect", HudSuiteRenderer.W_COACH_NEGLECT, PRIO_URGENT, 2, "NEGLECT", now));
            renderList.add(makeDemoTarget("macro", HudSuiteRenderer.W_COACH_MACRO, PRIO_HIGH, 1, "PHASE", now));
            renderList.add(makeDemoTarget("micro", HudSuiteRenderer.W_COACH_MICRO, PRIO_NORMAL, 1, "COMBAT", now));
        } else {
            pruneAndCollect(c, now, inCombat, renderList);
        }

        if (renderList.isEmpty()) {
            return;
        }

        // Sort highest priority first
        for (int i = 0; i < renderList.size() - 1; i++) {
            for (int j = i + 1; j < renderList.size(); j++) {
                if (renderList.get(j).priority > renderList.get(i).priority) {
                    FocusTarget tmp = renderList.get(i);
                    renderList.set(i, renderList.get(j));
                    renderList.set(j, tmp);
                }
            }
        }

        int maxAllowed = (c.focusArrowsMode == 0) ? 1 : Math.max(1, c.focusArrowsMaxCount);
        if (renderList.size() > maxAllowed) {
            renderList = renderList.subList(0, maxAllowed);
        }

        float anchorX = (sw * 0.5F) + c.focusArrowsOffsetX;
        float anchorY = (sh * 0.5F) + c.focusArrowsOffsetY;
        float baseRadius = c.focusArrowsRadius;
        float scale = c.focusArrowsSize / 100.0F;
        float stroke = Math.max(1.0F, c.focusArrowsThickness / 10.0F);
        float baseAlpha = (inCombat ? c.focusArrowsCombatOpacity : c.focusArrowsBaseOpacity) / 100.0F;
        if (baseAlpha <= 0.01F) {
            return;
        }

        float[] usedAngles = new float[renderList.size()];
        int[] laneIndex = new int[renderList.size()];

        // Compute target angles and resolve overlaps into orbital lanes
        for (int i = 0; i < renderList.size(); i++) {
            FocusTarget t = renderList.get(i);
            int[] b = HudSuiteRenderer.LAST_BOUNDS[t.panelWidgetId];
            float tx = (b[2] > 0) ? (b[0] + b[2] * 0.5F) : (sw * 0.5F);
            float ty = (b[3] > 0) ? (b[1] + b[3] * 0.5F) : (sh * 0.5F);

            float dx = tx - anchorX;
            float dy = ty - anchorY;
            float targetAngle = (Math.abs(dx) < 1.0F && Math.abs(dy) < 1.0F)
                    ? (float) (-Math.PI * 0.5D + i * 0.9D)
                    : (float) Math.atan2(dy, dx);

            if (!t.angleInit || !c.focusArrowsSmoothRotate) {
                t.smoothAngle = targetAngle;
                t.angleInit = true;
            } else {
                float diff = wrapRadians(targetAngle - t.smoothAngle);
                t.smoothAngle = wrapRadians(t.smoothAngle + diff * 0.22F);
            }

            float ang = t.smoothAngle;
            int lane = 0;
            float minSep = (float) Math.toRadians(Math.max(14.0F, c.focusArrowsSpacing * 1.6F));
            for (int k = 0; k < i; k++) {
                if (Math.abs(wrapRadians(ang - usedAngles[k])) < minSep) {
                    lane++;
                    ang += (lane % 2 == 1 ? 1.0F : -1.0F) * (minSep * 0.55F);
                }
            }
            usedAngles[i] = ang;
            laneIndex[i] = Math.min(2, lane);
        }

        for (int i = 0; i < renderList.size(); i++) {
            FocusTarget t = renderList.get(i);
            float animAlpha = computeFadeAlpha(c, t, now);
            if (animAlpha <= 0.01F) continue;

            float alpha = baseAlpha * animAlpha;
            if (c.focusArrowsMode == 2 && i > 0) {
                alpha *= 0.65F; // Priority Focus dims secondary arrows
            }

            float pulseScale = 1.0F;
            boolean allowPulse = c.focusArrowsPulse && !(inCombat && c.focusArrowsCombatNoPulse);
            if (allowPulse) {
                double period = Math.max(400.0D, t.priority == PRIO_URGENT ? (c.focusArrowsPulseMs * 0.62D) : c.focusArrowsPulseMs);
                float wave = (float) (0.5D + 0.5D * Math.sin((now / period) * Math.PI * 2.0D));
                pulseScale = 0.94F + wave * 0.14F;
                alpha *= (0.85F + wave * 0.15F);
            }

            float radius = baseRadius + laneIndex[i] * (c.focusArrowsSpacing * 0.55F);
            float ang = usedAngles[i];
            float px = anchorX + (float) Math.cos(ang) * radius;
            float py = anchorY + (float) Math.sin(ang) * radius;

            int rgb = resolveArrowColor(c, t);

            if (c.hudGlowEnabled) {
                GlowHelper.drawHudCircleGlow(px, py, 5.5F * scale * pulseScale, rgb,
                        Math.min(3, c.hudGlowStrength), Math.round(c.hudGlowOpacity * animAlpha));
            }

            drawArrowGeometry(px, py, ang, scale * pulseScale, stroke, c.focusArrowsStyle,
                    rgb, alpha, c.focusArrowsOutline, c.focusArrowsOutlineColor);

            if (c.focusArrowsUrgencyRing && t.priority >= PRIO_HIGH) {
                drawUrgencyRing(px, py, 6.2F * scale, t, now, rgb, alpha * 0.85F);
            }

            if ((c.focusArrowsShowCount && t.count > 1) || c.focusArrowsShowLabels) {
                String tag = "";
                if (c.focusArrowsShowLabels && t.label != null && !t.label.isEmpty()) {
                    tag = t.label;
                }
                if (c.focusArrowsShowCount && t.count > 1) {
                    tag = tag.isEmpty() ? ("[" + t.count + "]") : (tag + " [" + t.count + "]");
                }
                if (!tag.isEmpty()) {
                    float lx = anchorX + (float) Math.cos(ang) * (radius + 11.0F * scale);
                    float ly = anchorY + (float) Math.sin(ang) * (radius + 11.0F * scale);
                    int tw = HitJumpMod.getTextWidth(tag);
                    GL11.glPushMatrix();
                    GL11.glTranslatef(lx, ly, 0.0F);
                    GL11.glScalef(0.68F, 0.68F, 1.0F);
                    int aByte = Math.max(20, Math.min(255, Math.round(alpha * 255.0F)));
                    HudSuiteRenderer.drawScaledTagText(tag, -tw / 2, -4, (aByte << 24) | rgb);
                    GL11.glPopMatrix();
                }
            }
        }
    }

    private static void pruneAndCollect(HitJumpConfig c, long now, boolean inCombat, List<FocusTarget> out) {
        int fadeOutMs = c.focusArrowsFadeOut ? Math.max(50, c.focusArrowsFadeOutMs) : 0;
        for (int i = activeTargets.size() - 1; i >= 0; i--) {
            FocusTarget t = activeTargets.get(i);
            if (t.fadeOutStartMs == 0L && now >= t.expiresAtMs) {
                t.fadeOutStartMs = now;
            }
            if (t.fadeOutStartMs > 0L && (now - t.fadeOutStartMs) >= fadeOutMs) {
                activeTargets.remove(i);
                continue;
            }
            if (inCombat && c.focusArrowsCombatHideNormal) {
                if (!c.focusArrowsCombatKeepCritical || t.priority < PRIO_URGENT) {
                    continue;
                }
            }
            out.add(t);
        }
        if (selectedIndex >= activeTargets.size()) {
            selectedIndex = 0;
        }
    }

    private static FocusTarget makeDemoTarget(String id, int widgetId, int prio, int count, String label, long now) {
        FocusTarget t = new FocusTarget(id, widgetId, prio, count, label, now - 1000L, 12000L);
        t.expiresAtMs = now + 8000L;
        return t;
    }

    private static float computeFadeAlpha(HitJumpConfig c, FocusTarget t, long now) {
        float a = 1.0F;
        if (c.focusArrowsFadeIn && c.focusArrowsFadeInMs > 0) {
            float elapsed = (now - t.createdAtMs) / (float) c.focusArrowsFadeInMs;
            if (elapsed < 1.0F) {
                float clamped = Math.max(0.0F, elapsed);
                a *= (1.0F - (1.0F - clamped) * (1.0F - clamped));
            }
        }
        if (t.fadeOutStartMs > 0L) {
            if (!c.focusArrowsFadeOut || c.focusArrowsFadeOutMs <= 0) {
                return 0.0F;
            }
            float outRatio = (now - t.fadeOutStartMs) / (float) c.focusArrowsFadeOutMs;
            a *= Math.max(0.0F, 1.0F - outRatio);
        }
        return a;
    }

    private static int resolveArrowColor(HitJumpConfig c, FocusTarget t) {
        if (c.focusArrowsColorMode == 0) {
            return c.focusArrowsColor & 0xFFFFFF;
        }
        if (c.focusArrowsColorMode == 2) {
            if (t.priority >= PRIO_URGENT) return 0xFF4242;
            if (t.priority == PRIO_HIGH) return 0xFFAA33;
            if (t.priority == PRIO_NORMAL) return 0x55D4FF;
            return 0xA8B0BC;
        }
        // Per-Module default palette
        if (t.panelWidgetId == HudSuiteRenderer.W_COACH_NEGLECT) return 0xFF9933; // Orange
        if (t.panelWidgetId == HudSuiteRenderer.W_COACH_MICRO) return 0xFF4A4A;   // Red
        if (t.panelWidgetId == HudSuiteRenderer.W_COACH_MACRO) return 0x4CE2FF;   // Cyan
        if (t.panelWidgetId == HudSuiteRenderer.W_COACH_TIMERS) return 0x55FF88;  // Green
        if (t.panelWidgetId == HudSuiteRenderer.W_COACH_EXPLAIN) return 0xC678FF; // Purple
        return c.focusArrowsColor & 0xFFFFFF;
    }

    private static void drawArrowGeometry(
            float px, float py, float angleRad, float scale, float stroke, int style,
            int rgb, float alpha, boolean outline, int outlineRgb
    ) {
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        float or = ((outlineRgb >> 16) & 0xFF) / 255.0F;
        float og = ((outlineRgb >> 8) & 0xFF) / 255.0F;
        float ob = (outlineRgb & 0xFF) / 255.0F;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LINE_BIT | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_LINE_SMOOTH);

            GL11.glTranslatef(px, py, 0.0F);
            GL11.glRotatef((float) Math.toDegrees(angleRad), 0.0F, 0.0F, 1.0F);
            GL11.glScalef(scale, scale, 1.0F);

            if (style == 0) {
                // Chevron
                if (outline) {
                    GL11.glLineWidth(stroke + 1.8F);
                    GL11.glColor4f(or, og, ob, alpha * 0.85F);
                    GL11.glBegin(GL11.GL_LINE_STRIP);
                    GL11.glVertex2f(-3.2F, -3.6F);
                    GL11.glVertex2f(3.4F, 0.0F);
                    GL11.glVertex2f(-3.2F, 3.6F);
                    GL11.glEnd();
                }
                GL11.glLineWidth(stroke);
                GL11.glColor4f(r, g, b, alpha);
                GL11.glBegin(GL11.GL_LINE_STRIP);
                GL11.glVertex2f(-3.2F, -3.6F);
                GL11.glVertex2f(3.4F, 0.0F);
                GL11.glVertex2f(-3.2F, 3.6F);
                GL11.glEnd();
            } else if (style == 1) {
                // Pointer (Filled Dart)
                GL11.glColor4f(r, g, b, alpha);
                GL11.glBegin(GL11.GL_TRIANGLES);
                GL11.glVertex2f(4.6F, 0.0F);
                GL11.glVertex2f(-3.4F, -3.4F);
                GL11.glVertex2f(-1.4F, 0.0F);
                GL11.glVertex2f(4.6F, 0.0F);
                GL11.glVertex2f(-1.4F, 0.0F);
                GL11.glVertex2f(-3.4F, 3.4F);
                GL11.glEnd();
                if (outline) {
                    GL11.glLineWidth(1.2F);
                    GL11.glColor4f(or, og, ob, alpha * 0.9F);
                    GL11.glBegin(GL11.GL_LINE_LOOP);
                    GL11.glVertex2f(4.6F, 0.0F);
                    GL11.glVertex2f(-3.4F, -3.4F);
                    GL11.glVertex2f(-1.4F, 0.0F);
                    GL11.glVertex2f(-3.4F, 3.4F);
                    GL11.glEnd();
                }
            } else {
                // Solid Triangle
                GL11.glColor4f(r, g, b, alpha);
                GL11.glBegin(GL11.GL_TRIANGLES);
                GL11.glVertex2f(4.2F, 0.0F);
                GL11.glVertex2f(-3.2F, -3.5F);
                GL11.glVertex2f(-3.2F, 3.5F);
                GL11.glEnd();
                if (outline) {
                    GL11.glLineWidth(1.2F);
                    GL11.glColor4f(or, og, ob, alpha * 0.9F);
                    GL11.glBegin(GL11.GL_LINE_LOOP);
                    GL11.glVertex2f(4.2F, 0.0F);
                    GL11.glVertex2f(-3.2F, -3.5F);
                    GL11.glVertex2f(-3.2F, 3.5F);
                    GL11.glEnd();
                }
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private static void drawUrgencyRing(float cx, float cy, float radius, FocusTarget t, long now, int rgb, float alpha) {
        float frac = 1.0F;
        if (t.expiresAtMs < Long.MAX_VALUE && t.expiresAtMs > t.createdAtMs) {
            frac = Math.max(0.0F, Math.min(1.0F, (t.expiresAtMs - now) / (float) (t.expiresAtMs - t.createdAtMs)));
        }
        int segs = 20;
        int drawSegs = Math.max(2, Math.round(segs * frac));
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LINE_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_LINE_SMOOTH);
            GL11.glLineWidth(1.15F);
            GL11.glColor4f(r, g, b, alpha);
            GL11.glBegin(GL11.GL_LINE_STRIP);
            for (int i = 0; i <= drawSegs; i++) {
                double ang = -Math.PI * 0.5D + (Math.PI * 2.0D * i) / segs;
                GL11.glVertex2f(cx + (float) Math.cos(ang) * radius, cy + (float) Math.sin(ang) * radius);
            }
            GL11.glEnd();
        } finally {
            GL11.glPopAttrib();
        }
    }

    private static float wrapRadians(float rad) {
        while (rad > Math.PI) rad -= (float) (Math.PI * 2.0D);
        while (rad < -Math.PI) rad += (float) (Math.PI * 2.0D);
        return rad;
    }

    private static boolean isKeySafe(int code) {
        if (code <= 0 || code >= 256) return false;
        try { return Keyboard.isKeyDown(code); } catch (Throwable ignored) { return false; }
    }
}
