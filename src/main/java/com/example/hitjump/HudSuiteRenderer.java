package com.example.hitjump;

import net.minecraft.client.Minecraft;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

import java.awt.Color;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class HudSuiteRenderer {
    // Widget IDs shared with HudEditorScreen & FocusArrowsRenderer
    public static final int W_PARODY = 0;
    public static final int W_FPS = 1;
    public static final int W_CPS = 2;
    public static final int W_KEYSTROKES = 3;
    public static final int W_PAPER_DOLL = 4;
    public static final int W_COACH_TIMERS = 5;
    public static final int W_SCOREBOARD = 6;
    public static final int W_CHAT = 7;
    public static final int W_TAB = 8;
    public static final int W_KEYSTROKES_MOUSE = 9;
    public static final int W_KEYSTROKES_SPACE = 10;
    public static final int W_POTIONS = 11;
    public static final int W_COACH_MICRO = 12;
    public static final int W_COACH_MACRO = 13;
    public static final int W_COACH_NEGLECT = 14;
    public static final int W_COACH_EXPLAIN = 15;
    public static final int WIDGET_COUNT = 16;

    // Compatibility alias
    public static final int W_BEDWARS = W_COACH_MACRO;

    public static final String[] WIDGET_NAMES = {
            "Parody List", "FPS", "CPS", "Keystrokes", "Paper Doll",
            "Coach Timers", "Scoreboard", "Chat Box", "Tab List",
            "Keystrokes (Mouse)", "Keystrokes (Space)", "Potion HUD",
            "Coach Micro", "Coach Macro", "Neglect Guard", "Coach Explain"
    };

    private static final String[] POTION_NAMES = {
            "", "Speed", "Slowness", "Haste", "Mining Fatigue", "Strength",
            "Instant Health", "Instant Damage", "Jump Boost", "Nausea",
            "Regeneration", "Resistance", "Fire Res", "Water Breathing",
            "Invisibility", "Blindness", "Night Vision", "Hunger",
            "Weakness", "Poison", "Wither", "Health Boost", "Absorption", "Saturation"
    };

    private static final int[] POTION_COLORS = {
            0xFFFFFF, 0x7CAFC6, 0x788BA3, 0xE6CF4C, 0x7C734B, 0xC84644,
            0xF84444, 0x7A2424, 0x4BFF6E, 0x9E478C, 0xDF6FBE, 0xB86257,
            0xF0A646, 0x4E82DB, 0xA8B0C2, 0x626272, 0x5C62E8, 0x7AA672,
            0x7E847E, 0x68B848, 0x786A66, 0xF88F3E, 0x4A82DF, 0xF84444
    };

    public static final int[][] LAST_BOUNDS = new int[WIDGET_COUNT][4];

    private static final List<Long> leftClickTimes = new ArrayList<Long>();
    private static final List<Long> rightClickTimes = new ArrayList<Long>();
    private static boolean prevLeftMouse = false;
    private static boolean prevRightMouse = false;

    private static int fpsFrameCounter = 0;
    private static long fpsWindowStartMs = System.currentTimeMillis();
    private static int currentFps = 60;

    private static long paperDollActiveUntilMs = 0L;
    private static double prevPlayerX = 0.0D;
    private static double prevPlayerZ = 0.0D;

    // Reflection caches
    private static boolean optionsSearched = false;
    private static Field optionsObjectField = null;
    private static Field hideGuiField = null;
    private static Field guiScaleField = null;
    private static Field forceUnicodeField = null;

    private static boolean textRendererSearched = false;
    private static Object textRendererObj = null;
    private static Method textGetWidthMethod = null;
    private static Method textDrawShadowMethod = null;

    private static boolean renderMgrSearched = false;
    private static Object renderManagerObj = null;
    private static Method renderEntityPosYawMethod = null;

    private static boolean potionFieldsSearched = false;
    private static Field activePotionsMapField = null;
    private static Field potionIdField = null;
    private static Field potionDurationField = null;
    private static Field potionAmpField = null;
    private static Field potionMaxDurField = null;

    private static boolean scoreboardSearched = false;
    private static Field worldScoreboardField = null;
    private static Method sbGetObjSlotMethod = null;
    private static Method sbGetSortedScoresMethod = null;
    private static Method sbGetPlayerTeamMethod = null;
    private static Method objGetDisplayNameMethod = null;
    private static Method scoreGetNameMethod = null;
    private static Method scoreGetPointsMethod = null;
    private static Method teamFormatStringMethod = null;

    public static void pollInputs() {
        long now = System.currentTimeMillis();
        boolean left = false, right = false;
        try {
            left = Mouse.isButtonDown(0);
            right = Mouse.isButtonDown(1);
        } catch (Throwable ignored) {
        }
        if (left && !prevLeftMouse) leftClickTimes.add(now);
        if (right && !prevRightMouse) rightClickTimes.add(now);
        prevLeftMouse = left;
        prevRightMouse = right;
        pruneOld(leftClickTimes, now);
        pruneOld(rightClickTimes, now);
        FocusArrowsRenderer.pollKeybinds(HitJumpConfig.getInstance());
    }

    private static void pruneOld(List<Long> list, long now) {
        Iterator<Long> it = list.iterator();
        while (it.hasNext()) {
            if (now - it.next().longValue() > 1000L) it.remove();
            else break;
        }
    }

    public static void renderInWorld() {
        pollInputs();
        updateFpsCounter();

        Minecraft client = HitJumpMod.getCachedClient();
        if (client == null || client.player == null || client.world == null) return;
        if (client.screen instanceof HudEditorScreen) return;
        if (isHudHidden(client)) return;

        NickSpoofer.refreshRealName(client);

        int[] scaled = computeScaledResolution(client);
        int sw = scaled[0], sh = scaled[1];
        if (sw <= 0 || sh <= 0) return;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LIGHTING_BIT);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glOrtho(0.0D, sw, sh, 0.0D, 1000.0D, 3000.0D);

        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glTranslatef(0.0F, 0.0F, -2000.0F);

        try {
            renderAllWidgets(client, HitJumpConfig.getInstance(), sw, sh, false);
        } catch (Throwable ignored) {
        } finally {
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    public static void renderForEditor(int screenW, int screenH) {
        pollInputs();
        updateFpsCounter();
        Minecraft client = HitJumpMod.getCachedClient();
        if (client == null || screenW <= 0 || screenH <= 0) return;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LIGHTING_BIT);
        GL11.glPushMatrix();
        try {
            renderAllWidgets(client, HitJumpConfig.getInstance(), screenW, screenH, true);
        } catch (Throwable ignored) {
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private static void renderAllWidgets(Minecraft client, HitJumpConfig c, int sw, int sh, boolean editorMode) {
        ensureTextRenderer(client);
        if (textRendererObj == null) return;

        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        computeParodyBounds(c, sw, sh);
		if (c.godPlaceEnabled && c.godPlaceMode == 1 && c.godPlaceLockIndicator) {
            String lockBadge = "\u00A7b[Face-Lock]";
            int bw = getWidth(lockBadge);
            drawText(lockBadge, (sw - bw) / 2, (sh / 2) + 14, 0xFF55E5FF);
        }

        if (c.fpsHudEnabled || editorMode) renderFps(c);
        if (c.cpsHudEnabled || editorMode) renderCps(c);
        if (c.keystrokesEnabled || editorMode) renderKeystrokes(c, editorMode);
        if (c.potionHudEnabled || editorMode) renderPotionHud(client, c, editorMode);

        // 5 Modular Coach Boxes
        if (c.bedwarsTipsEnabled || editorMode) {
            if (c.coachTimersEnabled || editorMode) renderCoachTimers(c, sw, editorMode);
            if (c.coachMicroEnabled || editorMode) renderCoachMicro(c, editorMode);
            if (c.coachMacroEnabled || editorMode) renderCoachMacro(c, editorMode);
            if (c.coachNeglectEnabled || editorMode) renderCoachNeglect(c, sw, editorMode);
            if (c.coachExplainEnabled || editorMode) renderCoachExplain(c, sw, editorMode);
        }

        if (c.scoreboardHudEnabled || editorMode) renderScoreboard(client, c, sw, editorMode);
        if (c.chatHudEnabled || editorMode) renderChatBox(c, sh, editorMode);
        if (c.tabHudEnabled || editorMode) renderTabOverlay(client, c, sw, editorMode);
        if (c.paperDollEnabled || editorMode) renderPaperDoll(client, c, editorMode);

        boolean inCombat = CoachEngine.getState().inCombat
                || (client.player != null && HitJumpMod.getHurtTime(client.player) > 0);
        FocusArrowsRenderer.render(c, sw, sh, inCombat, editorMode);
    }

    // ---------- Potion Effects HUD ----------

    private static void renderPotionHud(Minecraft client, HitJumpConfig c, boolean editorMode) {
        List<String> lines = new ArrayList<String>();
        List<Integer> colors = new ArrayList<Integer>();

        if (client.player != null) {
            collectActivePotions(client.player, c, lines, colors);
        }

        if (lines.isEmpty()) {
            if (!editorMode) {
                clearBounds(W_POTIONS);
                return;
            }
            lines.add("Speed II  0:42");
            colors.add(POTION_COLORS[1]);
            lines.add("Invisibility  0:18");
            colors.add(POTION_COLORS[14]);
            lines.add("Jump Boost V  0:07");
            colors.add(0xFFFF5555);
        }

        float scale = clampScale(c.potionHudScale);
        int maxW = 0;
        for (int i = 0; i < lines.size(); i++) {
            int lw = getWidth(lines.get(i));
            if (lw > maxW) maxW = lw;
        }
        int padX = 5, padY = 3, step = 11;
        int localW = maxW + padX * 2 + 5;
        int localH = lines.size() * step + padY * 2;
        setBounds(W_POTIONS, c.potionHudX, c.potionHudY, Math.round(localW * scale), Math.round(localH * scale));

        GL11.glPushMatrix();
        GL11.glTranslatef(c.potionHudX, c.potionHudY, 0.0F);
        GL11.glScalef(scale, scale, 1.0F);
        if (c.hudGlowEnabled) {
            int gCol = resolveColor(c.potionHudColor, c.potionHudChroma, 0);
            GlowHelper.drawHudPanelGlow(0, 0, localW, localH, gCol, c.hudGlowStrength, c.hudGlowOpacity);
        }
        if (c.potionHudBgOpacity > 0) {
            drawRect(0, 0, localW, localH, c.potionHudBgColor, c.potionHudBgOpacity / 100.0F);
        }
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            int pRgb = colors.get(i).intValue() & 0xFFFFFF;
            int yPos = padY + i * step;
            int textRgb = c.potionHudChroma ? resolveColor(c.potionHudColor, true, i) : (c.potionHudColor & 0xFFFFFF);
            if (c.potionHudRightAlign) {
                int lw = getWidth(line);
                drawRect(localW - 3, yPos, localW - 1, yPos + 8, pRgb, 0.95F);
                drawText(line, localW - padX - 4 - lw, yPos, 0xFF000000 | textRgb);
            } else {
                drawRect(1, yPos, 3, yPos + 8, pRgb, 0.95F);
                drawText(line, padX + 3, yPos, 0xFF000000 | textRgb);
            }
        }
        GL11.glPopMatrix();
    }

    private static void collectActivePotions(Object player, HitJumpConfig c, List<String> lines, List<Integer> colors) {
        ensurePotionMapField(player);
        if (activePotionsMapField == null) return;
        try {
            Object mapObj = activePotionsMapField.get(player);
            if (!(mapObj instanceof Map)) return;
            Map rawMap = (Map) mapObj;
            if (rawMap.isEmpty()) return;

            boolean blinkOn = ((System.currentTimeMillis() / 320L) % 2L) == 0L;
            Iterator it = rawMap.values().iterator();
            while (it.hasNext()) {
                Object eff = it.next();
                if (eff == null) continue;
                ensurePotionEffectFields(eff);
                if (potionIdField == null || potionDurationField == null || potionAmpField == null) continue;

                int id = potionIdField.getInt(eff);
                int dur = potionDurationField.getInt(eff);
                int amp = potionAmpField.getInt(eff);
                boolean isMax = (potionMaxDurField != null && potionMaxDurField.getBoolean(eff)) || dur >= 32000;
                if (c.potionHudHideInfinite && isMax) continue;

                String name = (id >= 1 && id < POTION_NAMES.length) ? POTION_NAMES[id] : ("Effect " + id);
                String roman = toRoman(amp + 1);
                String timeStr = isMax ? "**:**" : formatTicks(dur);
                boolean low = (!isMax && dur <= 200);
                String prefix = (low && c.potionHudLowTimeBlink) ? (blinkOn ? "\u00A7c" : "\u00A7e") : "";
                lines.add(prefix + name + (roman.isEmpty() ? "" : (" " + roman)) + "  \u00A77" + timeStr);
                int col = (id >= 1 && id < POTION_COLORS.length) ? POTION_COLORS[id] : 0xFFFFFF;
                colors.add(low ? 0xFF4444 : col);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void ensurePotionMapField(Object player) {
        if (potionFieldsSearched || player == null) return;
        potionFieldsSearched = true;
        Class<?> livingBase = HitJumpMod.getLivingBaseClass(player);
        if (livingBase == null) return;
        try {
            for (Field f : livingBase.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) && Map.class.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    activePotionsMapField = f;
                    return;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void ensurePotionEffectFields(Object eff) {
        if (potionIdField != null || eff == null) return;
        try {
            Field[] fields = eff.getClass().getDeclaredFields();
            for (int i = 0; i <= fields.length - 6; i++) {
                if (isInstanceField(fields[i], int.class)
                        && isInstanceField(fields[i + 1], int.class)
                        && isInstanceField(fields[i + 2], int.class)
                        && isInstanceField(fields[i + 3], boolean.class)
                        && isInstanceField(fields[i + 4], boolean.class)
                        && isInstanceField(fields[i + 5], boolean.class)) {
                    potionIdField = fields[i];
                    potionDurationField = fields[i + 1];
                    potionAmpField = fields[i + 2];
                    potionMaxDurField = fields[i + 5];
                    potionIdField.setAccessible(true);
                    potionDurationField.setAccessible(true);
                    potionAmpField.setAccessible(true);
                    potionMaxDurField.setAccessible(true);
                    return;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static String toRoman(int level) {
        if (level <= 1) return "";
        if (level == 2) return "II";
        if (level == 3) return "III";
        if (level == 4) return "IV";
        if (level == 5) return "V";
        return String.valueOf(level);
    }

    private static String formatTicks(int ticks) {
        int totalSec = Math.max(0, ticks / 20);
        int mins = totalSec / 60;
        int secs = totalSec % 60;
        return mins + ":" + (secs < 10 ? "0" : "") + secs;
    }

    // ---------- 5 Modular Coach Boxes ----------

    private static void renderCoachTimers(HitJumpConfig c, int sw, boolean editorMode) {
        String strip = CoachEngine.getState().hudTimerStrip;
        if (strip == null || strip.isEmpty()) {
            if (!c.bedwarsTipsDemo && !editorMode) {
                clearBounds(W_COACH_TIMERS);
                return;
            }
            strip = "\u00A7bDia I: 18s \u00A77| \u00A7aEm I: 41s \u00A77| \u00A7eTraps: 1 \u00A77| \u00A7fMID";
        }
        float scale = clampScale(c.coachTimersScale);
        int w = Math.round((getWidth(strip) + 10) * scale);
        int drawX = (c.coachTimersX < 0) ? Math.max(4, (sw - w) / 2) : c.coachTimersX;
        renderPillWidget(W_COACH_TIMERS, strip, drawX, c.coachTimersY, c.coachTimersScale,
                c.bedwarsTipsColor, c.bedwarsTipsChroma, c.bedwarsTipsBgColor, c.bedwarsTipsBgOpacity, c);
    }

    private static void renderCoachMicro(HitJumpConfig c, boolean editorMode) {
        List<String> lines = new ArrayList<String>(CoachEngine.getState().hudMicroLines);
        if (lines.isEmpty() && (c.bedwarsTipsDemo || editorMode)) {
            lines.add("\u00A7c\u00A7l[MICRO] \u00A7fRed (1/2) DC'd -> Base open!");
            lines.add("\u00A7ePre-Gap vs Blue (Prot II + S1)");
        }
        if (lines.isEmpty()) {
            clearBounds(W_COACH_MICRO);
            return;
        }
        renderLineBoxWidget(W_COACH_MICRO, lines, c.coachMicroX, c.coachMicroY, c.coachMicroScale,
                c.bedwarsTipsColor, c.bedwarsTipsChroma, c.bedwarsTipsBgColor, c.bedwarsTipsBgOpacity, c);
    }

    private static void renderCoachMacro(HitJumpConfig c, boolean editorMode) {
        List<String> lines = new ArrayList<String>(CoachEngine.getState().hudMacroLines);
        if (lines.isEmpty()) {
            lines = BedwarsAdvisor.getDisplayLines(c);
        }
        if (lines.isEmpty() && (editorMode || c.bedwarsTipsDemo)) {
            lines = new ArrayList<String>();
            lines.add("\u00A7b\u00A7l[MACRO] \u00A7fRush Red OR grab NW Dia (4s)");
            lines.add("\u00A77Safe fallback: Green Base (Free)");
        }
        if (lines.isEmpty()) {
            clearBounds(W_COACH_MACRO);
            return;
        }
        renderLineBoxWidget(W_COACH_MACRO, lines, c.coachMacroX, c.coachMacroY, c.coachMacroScale,
                c.bedwarsTipsColor, c.bedwarsTipsChroma, c.bedwarsTipsBgColor, c.bedwarsTipsBgOpacity, c);
    }

    private static void renderCoachNeglect(HitJumpConfig c, int sw, boolean editorMode) {
        String msg = CoachEngine.getState().hudNeglectLine;
        if (msg == null || msg.isEmpty()) {
            if (!c.bedwarsTipsDemo && !editorMode) {
                clearBounds(W_COACH_NEGLECT);
                return;
            }
            msg = "\u00A76\u00A7l[NEGLECT] \u00A7fFireball in Slot 8 (Expected 5)";
        }
        float scale = clampScale(c.coachNeglectScale);
        int w = Math.round((getWidth(msg) + 10) * scale);
        int drawX = (c.coachNeglectX < 0) ? Math.max(4, (sw - w) / 2) : c.coachNeglectX;
        renderPillWidget(W_COACH_NEGLECT, msg, drawX, c.coachNeglectY, c.coachNeglectScale,
                c.bedwarsTipsColor, c.bedwarsTipsChroma, c.bedwarsTipsBgColor, c.bedwarsTipsBgOpacity, c);
    }

    private static void renderCoachExplain(HitJumpConfig c, int sw, boolean editorMode) {
        boolean held = HitJumpMod.isBindDown(c.coachExplainKeyCode);
        if (!held && !editorMode) {
            clearBounds(W_COACH_EXPLAIN);
            return;
        }
        List<String> lines = new ArrayList<String>(CoachEngine.getState().hudExplainLines);
        if (lines.isEmpty()) {
            lines.add("\u00A7d\u00A7l[WHY / OR TRADE-OFFS]");
            lines.add("\u00A7aPrimary: \u00A7fRush Red (1 defender DC'd)");
            lines.add("\u00A7eAlt OR: \u00A7fCollect NW Dia -> Prot II");
        }
        float scale = clampScale(c.coachExplainScale);
        int maxW = 0;
        for (int i = 0; i < lines.size(); i++) {
            int lw = getWidth(lines.get(i));
            if (lw > maxW) maxW = lw;
        }
        int boxW = Math.round((maxW + 10) * scale);
        int drawX = (c.coachExplainX < 0) ? Math.max(4, (sw - boxW) / 2) : c.coachExplainX;
        renderLineBoxWidget(W_COACH_EXPLAIN, lines, drawX, c.coachExplainY, c.coachExplainScale,
                c.bedwarsTipsColor, c.bedwarsTipsChroma, c.bedwarsTipsBgColor, c.bedwarsTipsBgOpacity, c);
    }

    // ---------- Core HUD Widgets ----------

    private static void renderFps(HitJumpConfig c) {
        renderPillWidget(W_FPS, currentFps + " FPS", c.fpsX, c.fpsY, c.fpsScale,
                c.fpsColor, c.fpsChroma, c.fpsBgColor, c.fpsBgOpacity, c);
    }

    private static void renderCps(HitJumpConfig c) {
        int l = leftClickTimes.size();
        int r = rightClickTimes.size();
        String text = (c.cpsMode == 1) ? (l + " LMB") : (c.cpsMode == 2 ? (r + " RMB") : (l + " | " + r + " CPS"));
        renderPillWidget(W_CPS, text, c.cpsX, c.cpsY, c.cpsScale,
                c.cpsColor, c.cpsChroma, c.cpsBgColor, c.cpsBgOpacity, c);
    }

    private static void renderPillWidget(int id, String text, int x, int y, int scalePct,
                                         int textColor, boolean chroma, int bgColor, int bgOpacity, HitJumpConfig c) {
        String safeText = NickSpoofer.sanitize(text);
        float scale = clampScale(scalePct);
        int padX = 5, padY = 3;
        int localW = getWidth(safeText) + padX * 2;
        int localH = 8 + padY * 2;
        setBounds(id, x, y, Math.round(localW * scale), Math.round(localH * scale));

        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0.0F);
        GL11.glScalef(scale, scale, 1.0F);
        int rgb = resolveColor(textColor, chroma, id);
        if (c.hudGlowEnabled) {
            GlowHelper.drawHudPanelGlow(0, 0, localW, localH, rgb, c.hudGlowStrength, c.hudGlowOpacity);
        }
        if (bgOpacity > 0) drawRect(0, 0, localW, localH, bgColor, bgOpacity / 100.0F);
        drawText(safeText, padX, padY, 0xFF000000 | rgb);
        GL11.glPopMatrix();
    }

    private static void renderKeystrokes(HitJumpConfig c, boolean editorMode) {
        float scale = clampScale(c.keystrokesScale);
        int box = 20, gap = 2;
        int totalW = box * 3 + gap * 2;
        int wasdH = box * 2 + gap;
        int mouseH = 18;
        int spaceH = 13;

        boolean wDown = isKeySafe(Keyboard.KEY_W);
        boolean aDown = isKeySafe(Keyboard.KEY_A);
        boolean sDown = isKeySafe(Keyboard.KEY_S);
        boolean dDown = isKeySafe(Keyboard.KEY_D);
        boolean lDown = isMouseSafe(0);
        boolean rDown = isMouseSafe(1);
        boolean spDown = isKeySafe(Keyboard.KEY_SPACE);

        float bgA = c.keystrokesBgOpacity / 100.0F;
        int textRgb = resolveColor(c.keystrokesColor, c.keystrokesChroma, 0);
        int mouseW = (totalW - gap) / 2;
        String lSub = c.keystrokesShowCps ? (leftClickTimes.size() + " CPS") : null;
        String rSub = c.keystrokesShowCps ? (rightClickTimes.size() + " CPS") : null;

        if (c.keystrokesSplitPieces) {
            if (c.keystrokesShowWasd || editorMode) {
                setBounds(W_KEYSTROKES, c.keystrokesX, c.keystrokesY, Math.round(totalW * scale), Math.round(wasdH * scale));
                GL11.glPushMatrix();
                GL11.glTranslatef(c.keystrokesX, c.keystrokesY, 0.0F);
                GL11.glScalef(scale, scale, 1.0F);
                if (c.hudGlowEnabled) GlowHelper.drawHudPanelGlow(0, 0, totalW, wasdH, textRgb, c.hudGlowStrength, c.hudGlowOpacity);
                drawKeyBox(box + gap, 0, box, box, "W", null, wDown, c.keystrokesBgColor, bgA, textRgb);
                drawKeyBox(0, box + gap, box, box, "A", null, aDown, c.keystrokesBgColor, bgA, textRgb);
                drawKeyBox(box + gap, box + gap, box, box, "S", null, sDown, c.keystrokesBgColor, bgA, textRgb);
                drawKeyBox((box + gap) * 2, box + gap, box, box, "D", null, dDown, c.keystrokesBgColor, bgA, textRgb);
                GL11.glPopMatrix();
            } else clearBounds(W_KEYSTROKES);

            if (c.keystrokesShowMouse || editorMode) {
                setBounds(W_KEYSTROKES_MOUSE, c.keystrokesMouseX, c.keystrokesMouseY, Math.round(totalW * scale), Math.round(mouseH * scale));
                GL11.glPushMatrix();
                GL11.glTranslatef(c.keystrokesMouseX, c.keystrokesMouseY, 0.0F);
                GL11.glScalef(scale, scale, 1.0F);
                if (c.hudGlowEnabled) GlowHelper.drawHudPanelGlow(0, 0, totalW, mouseH, textRgb, c.hudGlowStrength, c.hudGlowOpacity);
                drawKeyBox(0, 0, mouseW, mouseH, "LMB", lSub, lDown, c.keystrokesBgColor, bgA, textRgb);
                drawKeyBox(mouseW + gap, 0, totalW - mouseW - gap, mouseH, "RMB", rSub, rDown, c.keystrokesBgColor, bgA, textRgb);
                GL11.glPopMatrix();
            } else clearBounds(W_KEYSTROKES_MOUSE);

            if (c.keystrokesShowSpace || editorMode) {
                setBounds(W_KEYSTROKES_SPACE, c.keystrokesSpaceX, c.keystrokesSpaceY, Math.round(totalW * scale), Math.round(spaceH * scale));
                GL11.glPushMatrix();
                GL11.glTranslatef(c.keystrokesSpaceX, c.keystrokesSpaceY, 0.0F);
                GL11.glScalef(scale, scale, 1.0F);
                if (c.hudGlowEnabled) GlowHelper.drawHudPanelGlow(0, 0, totalW, spaceH, textRgb, c.hudGlowStrength, c.hudGlowOpacity);
                drawKeyBox(0, 0, totalW, spaceH, "-----", null, spDown, c.keystrokesBgColor, bgA, textRgb);
                GL11.glPopMatrix();
            } else clearBounds(W_KEYSTROKES_SPACE);
            return;
        }

        clearBounds(W_KEYSTROKES_MOUSE);
        clearBounds(W_KEYSTROKES_SPACE);

        boolean showWasd = c.keystrokesShowWasd;
        boolean showMouse = c.keystrokesShowMouse;
        boolean showSpace = c.keystrokesShowSpace;
        if (!showWasd && !showMouse && !showSpace) {
            if (!editorMode) { clearBounds(W_KEYSTROKES); return; }
            showWasd = true;
        }

        int totalH = 0;
        if (showWasd) totalH += wasdH;
        if (showMouse) totalH += (totalH > 0 ? gap : 0) + mouseH;
        if (showSpace) totalH += (totalH > 0 ? gap : 0) + spaceH;
        setBounds(W_KEYSTROKES, c.keystrokesX, c.keystrokesY, Math.round(totalW * scale), Math.round(totalH * scale));

        GL11.glPushMatrix();
        GL11.glTranslatef(c.keystrokesX, c.keystrokesY, 0.0F);
        GL11.glScalef(scale, scale, 1.0F);
        if (c.hudGlowEnabled) GlowHelper.drawHudPanelGlow(0, 0, totalW, totalH, textRgb, c.hudGlowStrength, c.hudGlowOpacity);

        int curY = 0;
        if (showWasd) {
            drawKeyBox(box + gap, curY, box, box, "W", null, wDown, c.keystrokesBgColor, bgA, textRgb);
            drawKeyBox(0, curY + box + gap, box, box, "A", null, aDown, c.keystrokesBgColor, bgA, textRgb);
            drawKeyBox(box + gap, curY + box + gap, box, box, "S", null, sDown, c.keystrokesBgColor, bgA, textRgb);
            drawKeyBox((box + gap) * 2, curY + box + gap, box, box, "D", null, dDown, c.keystrokesBgColor, bgA, textRgb);
            curY += wasdH + gap;
        }
        if (showMouse) {
            drawKeyBox(0, curY, mouseW, mouseH, "LMB", lSub, lDown, c.keystrokesBgColor, bgA, textRgb);
            drawKeyBox(mouseW + gap, curY, totalW - mouseW - gap, mouseH, "RMB", rSub, rDown, c.keystrokesBgColor, bgA, textRgb);
            curY += mouseH + gap;
        }
        if (showSpace) {
            drawKeyBox(0, curY, totalW, spaceH, "-----", null, spDown, c.keystrokesBgColor, bgA, textRgb);
        }
        GL11.glPopMatrix();
    }

    private static void drawKeyBox(int x, int y, int w, int h, String main, String sub,
                                   boolean pressed, int bgColor, float bgAlpha, int textRgb) {
        if (pressed) {
            drawRect(x, y, x + w, y + h, 0xFFFFFF, Math.min(0.85F, bgAlpha + 0.35F));
        } else if (bgAlpha > 0.01F) {
            drawRect(x, y, x + w, y + h, bgColor, bgAlpha);
        }
        int drawRgb = pressed ? 0x15171C : textRgb;
        if (sub == null) {
            int mw = getWidth(main);
            drawText(main, x + (w - mw) / 2, y + (h - 8) / 2, 0xFF000000 | drawRgb);
        } else {
            int mw = getWidth(main);
            drawText(main, x + (w - mw) / 2, y + 2, 0xFF000000 | drawRgb);
            GL11.glPushMatrix();
            GL11.glTranslatef(x + w / 2.0F, y + 11.0F, 0.0F);
            GL11.glScalef(0.65F, 0.65F, 1.0F);
            int sw = getWidth(sub);
            drawText(sub, -sw / 2, 0, 0xFF000000 | drawRgb);
            GL11.glPopMatrix();
        }
    }

    private static void renderScoreboard(Minecraft client, HitJumpConfig c, int sw, boolean editorMode) {
        List<String> lines = getScoreboardLines(client, c.scoreboardHideNumbers);
        if (lines.isEmpty()) {
            if (!editorMode) return;
            lines = new ArrayList<String>();
            lines.add("\u00A7e\u00A7lBED WARS");
            lines.add("Red: \u00A7a\u2714");
            lines.add("Blue: \u00A7a\u2714");
            lines.add("Green: \u00A7c\u2718");
        }
        float scale = clampScale(c.scoreboardScale);
        int maxW = 0;
        for (int i = 0; i < lines.size(); i++) {
            int lw = getWidth(NickSpoofer.sanitize(lines.get(i)));
            if (lw > maxW) maxW = lw;
        }
        int boxW = Math.round((maxW + 10) * scale);
        int drawX = (c.scoreboardX < 0) ? Math.max(4, sw - boxW - 6) : c.scoreboardX;
        renderLineBoxWidget(W_SCOREBOARD, lines, drawX, c.scoreboardY, c.scoreboardScale,
                c.scoreboardColor, c.scoreboardChroma, c.scoreboardBgColor, c.scoreboardBgOpacity, c);
    }

    private static void renderChatBox(HitJumpConfig c, int sh, boolean editorMode) {
        List<String> recent = BedwarsAdvisor.getRecentFormattedChat();
        List<String> lines = new ArrayList<String>();
        int limit = Math.min(c.chatHudMaxLines, recent.size());
        for (int i = limit - 1; i >= 0; i--) lines.add(recent.get(i));
        if (lines.isEmpty()) {
            if (!editorMode) return;
            lines.add("\u00A77[Chat] \u00A7fCustom Chat Box Preview");
            lines.add("\u00A7bBlue \u00A7fdestroyed \u00A7cRed \u00A7fBed!");
        }
        float scale = clampScale(c.chatHudScale);
        int boxH = Math.round((lines.size() * 10 + 6) * scale);
        int drawY = (c.chatHudY < 0) ? Math.max(4, sh - boxH - 42) : c.chatHudY;
        renderLineBoxWidget(W_CHAT, lines, c.chatHudX, drawY, c.chatHudScale,
                c.chatHudColor, c.chatHudChroma, c.chatHudBgColor, c.chatHudBgOpacity, c);
    }

    private static void renderTabOverlay(Minecraft client, HitJumpConfig c, int sw, boolean editorMode) {
        boolean tabHeld = isKeySafe(Keyboard.KEY_TAB);
        if (!tabHeld && !editorMode) return;

        List<String> names = getNearbyPlayerNames(client);
        if (names.isEmpty()) {
            names.add(NickSpoofer.sanitize("Player_1"));
            names.add("Player_2");
            names.add("Player_3");
        }
        List<String> lines = new ArrayList<String>();
        lines.add("\u00A7lPlayers (" + names.size() + ")");
        int cap = Math.min(names.size(), 16);
        for (int i = 0; i < cap; i++) lines.add(" " + names.get(i));

        float scale = clampScale(c.tabHudScale);
        int maxW = 0;
        for (int i = 0; i < lines.size(); i++) {
            int lw = getWidth(lines.get(i));
            if (lw > maxW) maxW = lw;
        }
        int boxW = Math.round((maxW + 12) * scale);
        int drawX = (c.tabHudX < 0) ? Math.max(4, (sw - boxW) / 2) : c.tabHudX;
        renderLineBoxWidget(W_TAB, lines, drawX, c.tabHudY, c.tabHudScale,
                c.tabHudColor, c.tabHudChroma, c.tabHudBgColor, c.tabHudBgOpacity, c);
    }

    private static void renderPaperDoll(Minecraft client, HitJumpConfig c, boolean editorMode) {
        if (client.player == null) return;
        float scale = clampScale(c.paperDollScale);
        int boxW = Math.round(36 * scale);
        int boxH = Math.round(54 * scale);
        int x = c.paperDollX, y = c.paperDollY;
        setBounds(W_PAPER_DOLL, x, y, boxW, boxH);

        if (c.paperDollDynamic && !editorMode) {
            HitJumpMod.ensureEntityMotionFields(client.player);
            boolean active = !client.player.onGround || isKeySafe(Keyboard.KEY_LSHIFT);
            if (!active && HitJumpMod.entityXField != null && HitJumpMod.entityZField != null) {
                try {
                    double px = HitJumpMod.entityXField.getDouble(client.player);
                    double pz = HitJumpMod.entityZField.getDouble(client.player);
                    double movedSq = (px - prevPlayerX) * (px - prevPlayerX) + (pz - prevPlayerZ) * (pz - prevPlayerZ);
                    prevPlayerX = px; prevPlayerZ = pz;
                    if (movedSq > 0.0004D) active = true;
                } catch (Throwable ignored) {}
            }
            long now = System.currentTimeMillis();
            if (active) paperDollActiveUntilMs = now + 2400L;
            if (now > paperDollActiveUntilMs) return;
        }

        ensureRenderManager(client);
        if (renderManagerObj == null || renderEntityPosYawMethod == null) return;

        float playerYaw = 0.0F;
        HitJumpMod.ensureEntityMotionFields(client.player);
        if (HitJumpMod.entityYawField != null) {
            try { playerYaw = HitJumpMod.entityYawField.getFloat(client.player); } catch (Throwable ignored) {}
        }

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LIGHTING_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(true);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_COLOR_MATERIAL);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

            float centerX = x + boxW / 2.0F;
            float baseY = y + boxH - 4.0F * scale;
            float modelScale = 23.0F * scale;

            GL11.glTranslatef(centerX, baseY, 60.0F);
            GL11.glScalef(-modelScale, modelScale, modelScale);
            GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
            GL11.glRotatef(playerYaw - 155.0F, 0.0F, 1.0F, 0.0F);

            renderEntityPosYawMethod.invoke(renderManagerObj, client.player, 0.0D, 0.0D, 0.0D, 0.0F, 1.0F);
        } catch (Throwable ignored) {
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void renderLineBoxWidget(int id, List<String> rawLines, int x, int y, int scalePct,
                                            int textColor, boolean chroma, int bgColor, int bgOpacity, HitJumpConfig c) {
        float scale = clampScale(scalePct);
        int maxW = 0;
        List<String> lines = new ArrayList<String>(rawLines.size());
        for (int i = 0; i < rawLines.size(); i++) {
            String safe = NickSpoofer.sanitize(rawLines.get(i));
            lines.add(safe);
            int lw = getWidth(safe);
            if (lw > maxW) maxW = lw;
        }
        int padX = 5, padY = 3, step = 10;
        int localW = maxW + padX * 2;
        int localH = lines.size() * step + padY * 2;
        setBounds(id, x, y, Math.round(localW * scale), Math.round(localH * scale));

        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0.0F);
        GL11.glScalef(scale, scale, 1.0F);
        if (c.hudGlowEnabled) {
            int gCol = resolveColor(textColor, chroma, id);
            GlowHelper.drawHudPanelGlow(0, 0, localW, localH, gCol, c.hudGlowStrength, c.hudGlowOpacity);
        }
        if (bgOpacity > 0) drawRect(0, 0, localW, localH, bgColor, bgOpacity / 100.0F);
        for (int i = 0; i < lines.size(); i++) {
            int rgb = resolveColor(textColor, chroma, i);
            drawText(lines.get(i), padX, padY + i * step, 0xFF000000 | rgb);
        }
        GL11.glPopMatrix();
    }

    private static void computeParodyBounds(HitJumpConfig c, int sw, int sh) {
        float scale = clampScale(c.parodyScale);
        int maxW = c.parodyShowHeader ? getWidth("\u00A7l" + (c.parodyHeaderText != null ? c.parodyHeaderText : "")) : 0;
        int count = 0;
        if (c.parodyLines != null) {
            for (int i = 0; i < c.parodyLines.size(); i++) {
                HitJumpConfig.ParodyLine pl = c.parodyLines.get(i);
                if (pl != null && pl.enabled && pl.text != null && !pl.text.trim().isEmpty()) {
                    count++;
                    int w = getWidth(pl.text.trim());
                    if (w > maxW) maxW = w;
                }
            }
        }
        int localW = Math.max(48, maxW + 10);
        int localH = Math.max(16, (c.parodyShowHeader ? 14 : 0) + count * 11);
        int bw = Math.round(localW * scale);
        int bh = Math.round(localH * scale);
        boolean isRight = (c.parodyCorner == 1 || c.parodyCorner == 3);
        boolean isBottom = (c.parodyCorner == 2 || c.parodyCorner == 3);
        int bx = isRight ? (sw - c.parodyOffsetX - bw) : c.parodyOffsetX;
        int by = isBottom ? (sh - c.parodyOffsetY - bh) : c.parodyOffsetY;
        setBounds(W_PARODY, bx, by, bw, bh);
    }

    private static void setBounds(int id, int x, int y, int w, int h) {
        LAST_BOUNDS[id][0] = x;
        LAST_BOUNDS[id][1] = y;
        LAST_BOUNDS[id][2] = Math.max(12, w);
        LAST_BOUNDS[id][3] = Math.max(12, h);
    }

    private static void clearBounds(int id) {
        LAST_BOUNDS[id][0] = 0;
        LAST_BOUNDS[id][1] = 0;
        LAST_BOUNDS[id][2] = 0;
        LAST_BOUNDS[id][3] = 0;
    }

    public static void drawScaledTagText(String text, int x, int y, int color) {
        drawText(text, x, y, color);
    }

    private static void updateFpsCounter() {
        fpsFrameCounter++;
        long now = System.currentTimeMillis();
        long elapsed = now - fpsWindowStartMs;
        if (elapsed >= 500L) {
            currentFps = (int) Math.round((fpsFrameCounter * 1000.0D) / elapsed);
            fpsFrameCounter = 0;
            fpsWindowStartMs = now;
        }
    }

    private static int resolveColor(int baseRgb, boolean chroma, int index) {
        if (!chroma) return baseRgb & 0xFFFFFF;
        float base = (System.currentTimeMillis() % 4500L) / 4500.0F;
        float hue = base - (index * 0.065F);
        hue = hue - (float) Math.floor(hue);
        return Color.HSBtoRGB(hue, 0.72F, 1.0F) & 0xFFFFFF;
    }

    private static float clampScale(int pct) {
        float s = pct / 100.0F;
        return s < 0.5F ? 0.5F : (s > 2.0F ? 2.0F : s);
    }

    private static void drawRect(float x0, float y0, float x1, float y1, int rgb, float alpha) {
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(r, g, b, alpha);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2f(x0, y0); GL11.glVertex2f(x0, y1);
        GL11.glVertex2f(x1, y1); GL11.glVertex2f(x1, y0);
        GL11.glEnd();
        GL11.glPopAttrib();
    }

    private static int getWidth(String text) {
        if (text == null || text.isEmpty()) return 0;
        if (textRendererObj != null && textGetWidthMethod != null) {
            try { return ((Integer) textGetWidthMethod.invoke(textRendererObj, text)).intValue(); } catch (Throwable ignored) {}
        }
        return text.length() * 6;
    }

    private static void drawText(String text, int x, int y, int color) {
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        try {
            if (textRendererObj != null && textDrawShadowMethod != null) {
                textDrawShadowMethod.invoke(textRendererObj, text, (float) x, (float) y, color);
            }
        } catch (Throwable ignored) {}
    }

    private static void ensureRenderManager(Minecraft client) {
        if (renderMgrSearched || client == null || client.player == null) return;
        renderMgrSearched = true;
        Class<?> entityBase = HitJumpMod.getEntityBaseClass(client.player);
        if (entityBase == null) return;
        for (Field f : client.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
            Object val;
            try { f.setAccessible(true); val = f.get(client); } catch (Throwable ignored) { continue; }
            if (val == null || val.getClass().isArray() || isSkippableClass(val.getClass())) continue;
            try {
                for (Method m : val.getClass().getMethods()) {
                    if (m.getReturnType() != boolean.class) continue;
                    Class<?>[] p = m.getParameterTypes();
                    if (p.length == 6 && p[0] == entityBase && p[1] == double.class && p[2] == double.class
                            && p[3] == double.class && p[4] == float.class && p[5] == float.class) {
                        renderManagerObj = val;
                        renderEntityPosYawMethod = m;
                        return;
                    }
                }
            } catch (Throwable ignored) {}
        }
    }

    private static List<String> getScoreboardLines(Minecraft client, boolean hideNumbers) {
        List<String> out = new ArrayList<String>();
        if (client == null || client.world == null) return out;
        ensureScoreboardReflection(client.world);
        if (worldScoreboardField == null || sbGetObjSlotMethod == null || sbGetSortedScoresMethod == null) return out;
        try {
            Object sb = worldScoreboardField.get(client.world);
            if (sb == null) return out;
            Object obj = sbGetObjSlotMethod.invoke(sb, 1);
            if (obj == null) return out;
            if (objGetDisplayNameMethod != null) {
                Object title = objGetDisplayNameMethod.invoke(obj);
                if (title instanceof String && !((String) title).isEmpty()) out.add((String) title);
            }
            Object scoresObj = sbGetSortedScoresMethod.invoke(sb, obj);
            if (!(scoresObj instanceof Collection)) return out;
            List<Object> list = new ArrayList<Object>((Collection<?>) scoresObj);
            int start = Math.max(0, list.size() - 15);
            for (int i = list.size() - 1; i >= start; i--) {
                Object score = list.get(i);
                if (score == null) continue;
                bindScoreMethods(score);
                if (scoreGetNameMethod == null) continue;
                String entry = (String) scoreGetNameMethod.invoke(score);
                if (entry == null || entry.startsWith("#")) continue;
                String formatted = entry;
                if (sbGetPlayerTeamMethod != null) {
                    Object team = sbGetPlayerTeamMethod.invoke(sb, entry);
                    if (team != null) {
                        bindTeamFormatMethod(team);
                        if (teamFormatStringMethod != null) {
                            Object res = teamFormatStringMethod.invoke(team, entry);
                            if (res instanceof String) formatted = (String) res;
                        }
                    }
                }
                if (!hideNumbers && scoreGetPointsMethod != null) {
                    int pts = ((Integer) scoreGetPointsMethod.invoke(score)).intValue();
                    formatted = formatted + " \u00A7c" + pts;
                }
                out.add(formatted);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private static void ensureScoreboardReflection(Object world) {
        if (scoreboardSearched || world == null) return;
        scoreboardSearched = true;
        Class<?> cls = world.getClass();
        while (cls != null && cls != Object.class && !isSkippableClass(cls)) {
            Field[] fields;
            try { fields = cls.getDeclaredFields(); } catch (Throwable ignored) { break; }
            for (Field f : fields) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive() || isSkippableClass(f.getType())) continue;
                Class<?> ft = f.getType();
                Method getSlot = null, getSorted = null, getTeam = null;
                try {
                    for (Method m : ft.getMethods()) {
                        Class<?>[] p = m.getParameterTypes();
                        Class<?> rt = m.getReturnType();
                        if (p.length == 1 && p[0] == int.class && !rt.isPrimitive() && !rt.isArray() && !isSkippableClass(rt) && rt != String.class) {
                            for (Method m2 : ft.getMethods()) {
                                Class<?>[] p2 = m2.getParameterTypes();
                                if (p2.length == 1 && p2[0] == rt && Collection.class.isAssignableFrom(m2.getReturnType())) {
                                    getSlot = m; getSorted = m2; break;
                                }
                            }
                        }
                        if (getSlot != null) break;
                    }
                    if (getSlot != null && getSorted != null) {
                        Class<?> objClass = getSlot.getReturnType();
                        for (Method om : objClass.getMethods()) {
                            if (om.getParameterTypes().length == 0 && om.getReturnType() == String.class && !"toString".equals(om.getName())) {
                                objGetDisplayNameMethod = om;
                            }
                        }
                        for (Method tm : ft.getMethods()) {
                            Class<?>[] tp = tm.getParameterTypes();
                            Class<?> trt = tm.getReturnType();
                            if (tp.length == 1 && tp[0] == String.class && !trt.isPrimitive() && !isSkippableClass(trt) && trt != objClass && trt != String.class) {
                                for (Method fm : trt.getMethods()) {
                                    Class<?>[] fp = fm.getParameterTypes();
                                    if (fp.length == 1 && fp[0] == String.class && fm.getReturnType() == String.class) {
                                        getTeam = tm; teamFormatStringMethod = fm; break;
                                    }
                                }
                                if (getTeam != null) break;
                            }
                        }
                        f.setAccessible(true);
                        worldScoreboardField = f;
                        sbGetObjSlotMethod = getSlot;
                        sbGetSortedScoresMethod = getSorted;
                        sbGetPlayerTeamMethod = getTeam;
                        return;
                    }
                } catch (Throwable ignored) {}
            }
            cls = cls.getSuperclass();
        }
    }

    private static void bindScoreMethods(Object score) {
        if (scoreGetNameMethod != null) return;
        for (Method m : score.getClass().getMethods()) {
            if (m.getParameterTypes().length != 0) continue;
            if (m.getReturnType() == String.class && !"toString".equals(m.getName())) scoreGetNameMethod = m;
            else if (m.getReturnType() == int.class && !"hashCode".equals(m.getName())) scoreGetPointsMethod = m;
        }
    }

    private static void bindTeamFormatMethod(Object team) {
        if (teamFormatStringMethod != null) return;
        for (Method m : team.getClass().getMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 1 && p[0] == String.class && m.getReturnType() == String.class) {
                teamFormatStringMethod = m; return;
            }
        }
    }

    private static List<String> getNearbyPlayerNames(Minecraft client) {
        List<String> names = new ArrayList<String>();
        if (client == null || client.world == null || client.player == null) return names;
        try {
            Class<?> playerBase = HitJumpMod.getPlayerBaseClass(client.player);
            List<?> best = null;
            Class<?> wc = client.world.getClass();
            while (wc != null && wc != Object.class && !isSkippableClass(wc)) {
                for (Field f : wc.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || !List.class.isAssignableFrom(f.getType())) continue;
                    f.setAccessible(true);
                    Object val = f.get(client.world);
                    if (val instanceof List) {
                        List<?> l = (List<?>) val;
                        if (l.contains(client.player) && (best == null || l.size() < best.size())) best = l;
                    }
                }
                wc = wc.getSuperclass();
            }
            if (best != null && playerBase != null) {
                Field profField = null;
                Method getName = null;
                for (Field pf : playerBase.getDeclaredFields()) {
                    if ("com.mojang.authlib.GameProfile".equals(pf.getType().getName())) {
                        pf.setAccessible(true); profField = pf; getName = pf.getType().getMethod("getName"); break;
                    }
                }
                if (profField != null && getName != null) {
                    for (int i = 0; i < best.size(); i++) {
                        Object p = best.get(i);
                        if (p != null && playerBase.isInstance(p)) {
                            Object prof = profField.get(p);
                            if (prof != null) {
                                Object n = getName.invoke(prof);
                                if (n instanceof String) {
                                    String raw = (String) n;
                                    names.add(NickSpoofer.sanitizePlayerLabel(raw, raw, p == client.player));
                                }
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return names;
    }

    private static int[] computeScaledResolution(Minecraft client) {
        if (client.screen != null && client.screen.width > 0 && client.screen.height > 0) {
            return new int[]{client.screen.width, client.screen.height};
        }
        int dw = 0, dh = 0;
        try { dw = Display.getWidth(); dh = Display.getHeight(); } catch (Throwable ignored) {}
        if (dw <= 0 || dh <= 0) return new int[]{854, 480};

        ensureOptionsFields(client);
        int guiScale = 0; boolean unicode = false;
        if (optionsObjectField != null) {
            try {
                Object opts = optionsObjectField.get(client);
                if (opts != null) {
                    if (guiScaleField != null) guiScale = guiScaleField.getInt(opts);
                    if (forceUnicodeField != null) unicode = forceUnicodeField.getBoolean(opts);
                }
            } catch (Throwable ignored) {}
        }
        int sf = 1, target = (guiScale == 0) ? 1000 : guiScale;
        while (sf < target && dw / (sf + 1) >= 320 && dh / (sf + 1) >= 240) sf++;
        if (unicode && sf % 2 != 0 && sf != 1) sf--;
        return new int[]{(int) Math.ceil(dw / (double) sf), (int) Math.ceil(dh / (double) sf)};
    }

    private static boolean isHudHidden(Minecraft client) {
        ensureOptionsFields(client);
        if (optionsObjectField != null && hideGuiField != null) {
            try {
                Object opts = optionsObjectField.get(client);
                if (opts != null) return hideGuiField.getBoolean(opts);
            } catch (Throwable ignored) {}
        }
        return false;
    }

    private static void ensureOptionsFields(Minecraft client) {
        if (optionsSearched || client == null) return;
        optionsSearched = true;
        for (Field f : client.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
            Object obj;
            try { f.setAccessible(true); obj = f.get(client); } catch (Throwable ignored) { continue; }
            if (obj == null || obj.getClass().isArray() || isSkippableClass(obj.getClass())) continue;
            Field[] fields;
            try { fields = obj.getClass().getDeclaredFields(); } catch (Throwable ignored) { continue; }
            for (int i = 0; i <= fields.length - 11; i++) {
                if (isInstanceField(fields[i], boolean.class) && isInstanceField(fields[i + 1], int.class)
                        && isInstanceField(fields[i + 2], boolean.class) && isInstanceField(fields[i + 5], String.class)
                        && isInstanceField(fields[i + 8], float.class) && isInstanceField(fields[i + 9], float.class)) {
                    try {
                        optionsObjectField = f;
                        hideGuiField = fields[i]; hideGuiField.setAccessible(true);
                        if (i + 14 < fields.length && isInstanceField(fields[i + 11], int.class) && isInstanceField(fields[i + 14], boolean.class)) {
                            guiScaleField = fields[i + 11]; forceUnicodeField = fields[i + 14];
                            guiScaleField.setAccessible(true); forceUnicodeField.setAccessible(true);
                        }
                    } catch (Throwable ignored) {}
                    return;
                }
            }
        }
    }

    private static void ensureTextRenderer(Minecraft client) {
        if (textRendererSearched || client == null) return;
        textRendererSearched = true;
        for (Field f : client.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
            Object val;
            try { f.setAccessible(true); val = f.get(client); } catch (Throwable ignored) { continue; }
            if (val == null || val.getClass().isArray() || isSkippableClass(val.getClass())) continue;
            Method w = null, sh = null, pl = null;
            try {
                for (Method m : val.getClass().getMethods()) {
                    if (m.getReturnType() != int.class) continue;
                    Class<?>[] p = m.getParameterTypes();
                    if (p.length == 1 && p[0] == String.class) w = m;
                    else if (p.length == 4 && p[0] == String.class && p[1] == float.class && p[2] == float.class && p[3] == int.class) sh = m;
                    else if (p.length == 4 && p[0] == String.class && p[1] == int.class && p[2] == int.class && p[3] == int.class) pl = m;
                }
            } catch (Throwable ignored) { continue; }
            if (w != null && sh != null && pl != null) {
                textRendererObj = val; textGetWidthMethod = w; textDrawShadowMethod = sh; return;
            }
        }
    }

    private static boolean isKeySafe(int k) {
        try { return Keyboard.isKeyDown(k); } catch (Throwable ignored) { return false; }
    }

    private static boolean isMouseSafe(int b) {
        try { return Mouse.isButtonDown(b); } catch (Throwable ignored) { return false; }
    }

    private static boolean isInstanceField(Field f, Class<?> t) {
        return !Modifier.isStatic(f.getModifiers()) && f.getType() == t;
    }

    private static boolean isSkippableClass(Class<?> cls) {
        if (cls == null) return true;
        String n = cls.getName();
        return n.startsWith("java.") || n.startsWith("javax.") || n.startsWith("jdk.") || n.startsWith("sun.")
                || n.startsWith("com.google.") || n.startsWith("org.apache.") || n.startsWith("io.netty.")
                || n.startsWith("it.unimi.") || n.startsWith("org.lwjgl.") || n.startsWith("org.slf4j.");
    }
}
