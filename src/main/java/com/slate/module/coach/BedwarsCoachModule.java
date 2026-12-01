package com.slate.module.coach;

import com.slate.coach.CoachAnalytics;
import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlateGlState;
import com.slate.core.SlatePlayerUtil;
import com.slate.hud.SlateHudRenderer;
import com.slate.render.SlateWorldUtil;
import com.slate.ui.SlateGuiHelper;
import com.slate.ui.SlateTheme;
import net.minecraft.client.Minecraft;

import java.util.List;

public class BedwarsCoachModule extends Module {
    public final Setting.ModeSetting gameMode = register(new Setting.ModeSetting(
            "mode", "Queue Mode", "Tunes neighbor-rush pacing and generator timers for Solos/Doubles vs 3s/4s.",
            "General", 0, "Auto / Solos-2s", "3s / 4s"
    ));
    public final Setting.BoolSetting showTimers = register(new Setting.BoolSetting(
            "timers", "Resource Timers", "Displays live Diamond (30s) and Emerald (65s) spawn countdowns.",
            "HUD", true
    ));
    public final Setting.BoolSetting showPraisePopups = register(new Setting.BoolSetting(
            "praise", "'Nice! (+1)' Popups", "Shows an animated emerald +1 toast when you execute a coach recommendation.",
            "Animation", true
    ));
    public final Setting.BoolSetting showAnalytics = register(new Setting.BoolSetting(
            "analytics", "Show Analytics Row", "Displays your persistent Coach Score (+1s) and Win Rate on the Coach card.",
            "HUD", true
    ));
    public final Setting.NumberSetting hudPosX = register(new Setting.NumberSetting(
            "pos_x", "HUD Position X", "Horizontal position of the Bedwars Coach HUD card.",
            "HUD", 4.0D, 600.0D, 10.0D, 2.0D, "px"
    ));
    public final Setting.NumberSetting hudPosY = register(new Setting.NumberSetting(
            "pos_y", "HUD Position Y", "Vertical position of the Bedwars Coach HUD card.",
            "HUD", 4.0D, 400.0D, 195.0D, 2.0D, "px"
    ));
    public final Setting.ColorSetting accentColor = register(new Setting.ColorSetting(
            "accent", "Coach Accent", "Accent color, opacity, and chroma for phase badges and borders.",
            "Visual", 0x66BB6A, 95, false
    ));
    public final Setting.BoolSetting preview = addPreviewSetting(
            "Shows a live Bedwars Coach card with a sample 'Nice! (+1)' popup so you can position and style it."
    );

    // Live match & decision state
    private long matchStartMs = 0L;
    private String currentPhase = "OPENING";
    private String currentPrompt = "Gather 16+ Iron -> Rush Neighbor";
    private String lastCompletedTag = "";
    private boolean hadBlocksBefore = false;

    // Animated "Nice! (+1)" toast state
    private String praiseText = "";
    private long praiseStartMs = 0L;
    private float praiseAnim = 0.0F;

    public BedwarsCoachModule() {
        super(
                "bedwars_coach",
                "Bedwars AI Coach",
                Category.COACH,
                "Neighbor-first routing, resource timers, phase economy prompts, 'Nice! (+1)' popups, and analytics.",
                "ON: Fuses your hotbar state, nearby enemy proximity, and match phase into crisp chess-style Bedwars prompts:\n" +
                "- Opening: Neighbor-first island rush & fast bed defense.\n" +
                "- Mid-Game: Diamond upgrade timing & Emerald mid control.\n" +
                "- Combat: Awards 'Nice! (+1)' popups and saves persistent analytics to config/slate/coach_analytics.json."
        );
    }

    @Override
    public void onEnable() {
        if (matchStartMs == 0L) matchStartMs = System.currentTimeMillis();
    }

    @Override
    public void onClientTick(Minecraft client) {
        if (client == null || client.player == null) return;
        if (matchStartMs == 0L) matchStartMs = System.currentTimeMillis();

        long elapsedSec = (System.currentTimeMillis() - matchStartMs) / 1000L;
        boolean holdingBlocks = SlatePlayerUtil.isHoldingBlock(client.player);
        boolean holdingWeapon = SlatePlayerUtil.isHoldingWeapon(client.player);
        Object closestEnemy = SlatePlayerUtil.findClosestEnemyInRange(client, 18.0D, true, false);

        // Award "+1" when player transitions to blocks for the neighbor rush
        if (!hadBlocksBefore && holdingBlocks && elapsedSec < 90L && !"rush_blocks".equals(lastCompletedTag)) {
            triggerPraise("Nice! (+1) Rush Ready");
            lastCompletedTag = "rush_blocks";
        }
        hadBlocksBefore = holdingBlocks;

        // Evaluate phase & chess-style tactical prompt
        if (closestEnemy != null) {
            double[] eb = SlateWorldUtil.getEntityBounds(closestEnemy, 1.0F);
            double dist = (eb != null) ? SlateWorldUtil.distanceToCam(eb[6], eb[7], eb[8]) : 10.0D;
            currentPhase = "COMBAT";
            if (dist <= 6.5D) {
                currentPrompt = holdingWeapon
                        ? "Hold height · W-tap on first hit"
                        : "Swap to Sword immediately!";
            } else {
                currentPrompt = "Enemy " + Math.round(dist) + "m away · Cut bridge angle";
            }
        } else if (elapsedSec < 75L) {
            currentPhase = "OPENING";
            currentPrompt = holdingBlocks
                    ? "Bridge to Neighbor Island first"
                    : "Grab Wool -> Fast 1st Rush";
        } else if (elapsedSec < 240L) {
            currentPhase = "DIAMONDS";
            currentPrompt = (gameMode.getIndex() == 0)
                    ? "Secure 4 Diamonds -> Sharp + Prot"
                    : "Control Diamond Gen -> Prot II";
        } else {
            currentPhase = "MID CONTROL";
            currentPrompt = "Cycle Emeralds · Keep Pearls & GApps";
        }
    }

    @Override
    public void onChatMessage(String rawFormatted, String cleanText) {
        if (cleanText == null) return;
        String low = cleanText.toLowerCase();
        if (low.contains("bed destruction") && low.contains("was destroyed by")) {
            triggerPraise("Nice! (+1) Bed Broken");
            CoachAnalytics.get().totalBedsBroken++;
            CoachAnalytics.get().save();
        } else if (low.contains("victory!") || low.contains("1st killer")) {
            CoachAnalytics.get().recordMatchEnd(true, 0);
            matchStartMs = System.currentTimeMillis();
        } else if (low.contains("game over!") || low.contains("you have been eliminated")) {
            CoachAnalytics.get().recordMatchEnd(false, 0);
            matchStartMs = System.currentTimeMillis();
        }
    }

    private void triggerPraise(String label) {
        CoachAnalytics.get().recordGoodDecision();
        this.praiseText = label;
        this.praiseStartMs = System.currentTimeMillis();
    }

    @Override
    public void onRender2D(Minecraft client, int screenW, int screenH, float tickDelta) {
        boolean isPreview = preview.get() && !isEnabled();
        if (!isEnabled() && !preview.get()) return;

        Object tr = SlateGuiHelper.getTextRenderer(client);
        if (tr == null) return;

        int accentArgb = accentColor.resolveArgb(0.0F);
        int accentRgb = accentArgb & 0xFFFFFF;

        String phase = isPreview ? "OPENING" : currentPhase;
        String prompt = isPreview ? "Bridge to Neighbor Island first" : currentPrompt;

        long elapsedSec = (matchStartMs == 0L) ? 0L : ((System.currentTimeMillis() - matchStartMs) / 1000L);
        int diaCycle = (gameMode.getIndex() == 0) ? 30 : 20;
        int emCycle = (gameMode.getIndex() == 0) ? 65 : 50;
        int diaLeft = diaCycle - (int) (elapsedSec % diaCycle);
        int emLeft = emCycle - (int) (elapsedSec % emCycle);

        String timerLine = "\u00A7bDia " + diaLeft + "s  \u00A77|  \u00A7aEm " + emLeft + "s";
        CoachAnalytics ca = CoachAnalytics.get();
        String statsLine = "\u00A77Score: \u00A7a+" + ca.totalGoodDecisions + "  \u00A77WR: \u00A7f" + ca.getWinRatePct() + "%";

        int w = Math.max(138, SlateGuiHelper.textWidth(tr, prompt) + 16);
        int h = 28 + (showTimers.get() ? 12 : 0) + (showAnalytics.get() ? 11 : 0);

        double x = Math.min(screenW - w - 4, hudPosX.get());
        double y = Math.min(screenH - h - 4, hudPosY.get());

        SlateHudRenderer.drawHudCardFromGlobal(x, y, w, h, 5.0D);
        SlateGlState.drawRoundedRect(x, y + 4, 2.5D, h - 8, 1.2D, 0xFF000000 | accentRgb);

        // Header: COACH + Phase Pill
        SlateGuiHelper.drawText(tr, "COACH", (float) (x + 8), (float) (y + 5), 0xFF000000 | accentRgb, true);
        int pw = SlateGuiHelper.textWidth(tr, phase);
        SlateGuiHelper.drawText(tr, phase, (float) (x + w - pw - 6), (float) (y + 5), 0xFFCBD5E1, true);

        // Main tactical prompt
        SlateGuiHelper.drawText(tr, prompt, (float) (x + 8), (float) (y + 16), 0xFFFFFFFF, true);

        int cy = (int) y + 28;
        if (showTimers.get()) {
            SlateGuiHelper.drawText(tr, timerLine, (float) (x + 8), cy, 0xFFFFFFFF, true);
            cy += 12;
        }
        if (showAnalytics.get()) {
            SlateGuiHelper.drawText(tr, statsLine, (float) (x + 8), cy, 0xFFFFFFFF, true);
        }

        // Animated "Nice! (+1)" Congratulation Popup
        boolean showToast = showPraisePopups.get() && (isPreview || (System.currentTimeMillis() - praiseStartMs < 2400L && !praiseText.isEmpty()));
        praiseAnim = SlateTheme.approach(praiseAnim, showToast ? 1.0F : 0.0F, 12.0F);
        if (praiseAnim > 0.04F) {
            String toast = isPreview ? "Nice! (+1) Rush Ready" : praiseText;
            int tw = SlateGuiHelper.textWidth(tr, toast) + 14;
            double tx = x + (w - tw) * 0.5D;
            double ty = y - 18.0D - (1.0F - praiseAnim) * 6.0D;
            int a = Math.round(230 * praiseAnim);
            SlateGlState.drawRoundedRect(tx, ty, tw, 14, 4, (a << 24) | 0x064E3B);
            SlateGlState.drawRoundedOutline(tx, ty, tw, 14, 4, 1.0F, (a << 24) | 0x4ADE80);
            SlateGuiHelper.drawCenteredText(tr, toast, (float) (tx + tw * 0.5D), (float) (ty + 3.0D), (a << 24) | 0xECFDF5, true);
        }
    }
}
