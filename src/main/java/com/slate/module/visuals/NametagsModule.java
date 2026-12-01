package com.slate.module.visuals;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlateGlState;
import com.slate.core.SlateHooks;
import com.slate.manager.LocalNicker;
import com.slate.render.SlateWorldUtil;
import com.slate.ui.SlateGuiHelper;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;

import java.util.List;

public class NametagsModule extends Module {
    public final Setting.BoolSetting overrideVanilla = register(new Setting.BoolSetting(
            "override_vanilla", "Hide Vanilla Names", "Signals the renderer to hide vanilla nametags when custom tags are ON.",
            "General", true
    ));
    public final Setting.BoolSetting showHealth = register(new Setting.BoolSetting(
            "health", "Show Health", "Displays exact player HP next to their name.",
            "Visual", true
    ));
    public final Setting.BoolSetting showDistance = register(new Setting.BoolSetting(
            "distance", "Show Distance Tag", "Displays player distance in meters with customizable opacity.",
            "Visual", true
    ));
    public final Setting.NumberSetting distanceOpacity = register(new Setting.NumberSetting(
            "dist_opacity", "Distance Opacity", "Opacity of the player distance readout.",
            "Visual", 15.0D, 100.0D, 90.0D, 5.0D, "%"
    ));
    public final Setting.BoolSetting showEquipment = register(new Setting.BoolSetting(
            "equipment", "Equipment & Enchants", "Shows held weapon, armor tier, and enchantments (S1/P2) above the nametag.",
            "Visual", true
    ));
    public final Setting.BoolSetting showStrength = register(new Setting.BoolSetting(
            "strength", "Strength Indicator", "Shows + (you deal more), = (even), or - (enemy stronger) based on gear.",
            "Visual", true
    ));
    public final Setting.BoolSetting showTntTimer = register(new Setting.BoolSetting(
            "tnt_timer", "TNT Fuse Countdown", "Renders a live fuse countdown tag over primed TNT.",
            "Visual", true
    ));
    public final Setting.ColorSetting bgColor = register(new Setting.ColorSetting(
            "bg_color", "Tag Background", "Background color and opacity behind nametags.",
            "Visual", 0x0B0E14, 58, false
    ));
    public final Setting.NumberSetting tagScale = register(new Setting.NumberSetting(
            "scale", "Tag Scale", "Size multiplier for nametags and equipment bars.",
            "Visual", 0.65D, 1.5D, 0.92D, 0.05D, "x"
    ));
    public final Setting.NumberSetting renderRange = register(new Setting.NumberSetting(
            "range", "Render Range", "Maximum distance in meters to render nametags.",
            "Render", 8.0D, 160.0D, 64.0D, 4.0D, "m"
    ));
    public final Setting.BoolSetting ignoreInvisibles = register(new Setting.BoolSetting(
            "ignore_invis", "Ignore Invisibles", "Hide nametags for invisible players.",
            "Render", true
    ));
    public final Setting.BoolSetting preview = addPreviewSetting(
            "Shows a live sample Nametag with Equipment, Strength (+), Health, and Distance on screen."
    );

    public NametagsModule() {
        super(
                "nametags",
                "Nametags & Tags",
                Category.VISUALS,
                "Enhanced player nametags with Equipment, Strength (+/=/-), Distance, and TNT Timer.",
                "ON: Renders crisp screen-projected player nametags showing sanitized username, Health, Distance (with custom opacity), Equipment & Enchantments (e.g. DSwd S2 | IP1), Strength Comparator (+ / = / -), and live TNT fuse countdown tags.\n" +
                "Integrates directly with Local Nicker so spoofed names stay consistent everywhere."
        );
    }

    @Override
    public void onClientTick(Minecraft client) {
        SlateHooks.hideVanillaNametags = isEnabled() && overrideVanilla.get();
    }

    @Override
    public void onDisable() {
        SlateHooks.hideVanillaNametags = false;
    }

    @Override
    public void onRender2D(Minecraft client, int screenW, int screenH, float tickDelta) {
        Object tr = SlateGuiHelper.getTextRenderer(client);
        if (tr == null) return;

        float sc = tagScale.getFloat();
        int bgArgb = bgColor.resolveArgb(0.0F);

        if (preview.get()) {
            drawTagPill(tr, screenW * 0.36F, screenH * 0.32F, sc, bgArgb,
                    "\u00A7bDSwd S1 \u00A77| \u00A7fI P1",
                    "\u00A7a+ \u00A7fOpponent \u00A7a18.5",
                    showDistance.get() ? "14m" : "");
        }

        if (!isEnabled() || !SlateWorldUtil.matricesValid || client == null || client.player == null) return;

        double maxR = renderRange.get();
        double myPower = showStrength.get() ? SlateWorldUtil.estimateCombatPower(client.player) : 0.0D;

        // 1. Player Nametags + Equipment + Strength + Distance
        List<?> players = SlateWorldUtil.getLoadedPlayers(client);
        for (int i = 0; i < players.size(); i++) {
            Object p = players.get(i);
            if (p == null || p == client.player || SlateWorldUtil.isEntityDead(p)) continue;
            if (ignoreInvisibles.get() && SlateWorldUtil.isEntityInvisible(p)) continue;

            double[] b = SlateWorldUtil.getEntityBounds(p, SlateWorldUtil.lastTickDelta);
            if (b == null) continue;
            double dist = SlateWorldUtil.distanceToCam(b[6], b[7], b[8]);
            if (dist > maxR) continue;

            float[] proj = SlateWorldUtil.projectToScreen(
                    b[6] - SlateWorldUtil.camX,
                    (b[4] + 0.36D) - SlateWorldUtil.camY,
                    b[8] - SlateWorldUtil.camZ,
                    screenW, screenH
            );
            if (proj == null) continue;

            String rawName = SlateWorldUtil.getEntityDisplayName(p);
            if (rawName.isEmpty()) continue;
            String safeName = LocalNicker.get().sanitizePlayerLabel(rawName, false);

            StringBuilder main = new StringBuilder();
            if (showStrength.get()) {
                double diff = myPower - SlateWorldUtil.estimateCombatPower(p);
                if (diff > 1.2D) main.append("\u00A7a+ ");
                else if (diff < -1.2D) main.append("\u00A7c- ");
                else main.append("\u00A7e= ");
            }
            main.append("\u00A7f").append(safeName);

            if (showHealth.get()) {
                float hp = SlateWorldUtil.getEntityHealth(p);
                if (hp >= 0.0F) {
                    String hc = (hp >= 14.0F) ? "\u00A7a" : (hp >= 8.0F ? "\u00A7e" : "\u00A7c");
                    main.append(" ").append(hc).append(String.format("%.1f", hp));
                }
            }

            String equipLine = showEquipment.get() ? buildEquipmentLine(p) : "";
            String distStr = showDistance.get() ? (Math.round(dist) + "m") : "";
            drawTagPill(tr, proj[0], proj[1], sc, bgArgb, equipLine, main.toString(), distStr);
        }

        // 2. TNT Fuse Countdown Tags
        if (showTntTimer.get()) {
            List<?> all = SlateWorldUtil.getLoadedEntities(client);
            for (int i = 0; i < all.size(); i++) {
                Object ent = all.get(i);
                int fuse = SlateWorldUtil.getTntFuseTicks(ent);
                if (fuse < 0) continue;
                double[] b = SlateWorldUtil.getEntityBounds(ent, SlateWorldUtil.lastTickDelta);
                if (b == null) continue;
                if (SlateWorldUtil.distanceToCam(b[6], b[7], b[8]) > maxR) continue;
                float[] proj = SlateWorldUtil.projectToScreen(
                        b[6] - SlateWorldUtil.camX, (b[4] + 0.25D) - SlateWorldUtil.camY, b[8] - SlateWorldUtil.camZ,
                        screenW, screenH
                );
                if (proj == null) continue;
                float sec = fuse / 20.0F;
                String col = (sec <= 1.2F) ? "\u00A7c" : (sec <= 2.5F ? "\u00A7e" : "\u00A7a");
                drawTagPill(tr, proj[0], proj[1], sc, bgArgb, "", "\u00A7fTNT " + col + String.format("%.1fs", sec), "");
            }
        }
    }

    private String buildEquipmentLine(Object player) {
        StringBuilder sb = new StringBuilder();
        String held = SlateWorldUtil.formatShortEquipmentTag(SlateWorldUtil.getHeldItem(player));
        if (!held.isEmpty()) sb.append(held);

        Object[] armor = SlateWorldUtil.getArmorArray(player);
        if (armor != null) {
            StringBuilder armSb = new StringBuilder();
            for (int i = armor.length - 1; i >= 0; i--) {
                String t = SlateWorldUtil.formatShortEquipmentTag(armor[i]);
                if (!t.isEmpty()) {
                    if (armSb.length() > 0) armSb.append(" ");
                    armSb.append(t);
                }
            }
            if (armSb.length() > 0) {
                if (sb.length() > 0) sb.append(" \u00A77| ");
                sb.append(armSb);
            }
        }
        return sb.toString();
    }

    private void drawTagPill(Object tr, float cx, float cy, float scale, int bgArgb,
                             String topEquip, String mainLine, String distText) {
        GL11.glPushMatrix();
        GL11.glTranslatef(cx, cy, 0.0F);
        GL11.glScalef(scale, scale, 1.0F);
        try {
            int mainW = SlateGuiHelper.textWidth(tr, mainLine);
            int distW = distText.isEmpty() ? 0 : (SlateGuiHelper.textWidth(tr, distText) + 5);
            int totalW = mainW + distW + 8;

            SlateGlState.drawRoundedRect(-totalW * 0.5D, -12.0D, totalW, 12.0D, 3.0D, bgArgb);
            float textX = -totalW * 0.5F + 4.0F;
            SlateGuiHelper.drawText(tr, mainLine, textX, -10.0F, 0xFFFFFFFF, true);

            if (!distText.isEmpty()) {
                int da = Math.round((distanceOpacity.getFloat() / 100.0F) * 255.0F);
                int distArgb = (Math.max(15, Math.min(255, da)) << 24) | 0x94A3B8;
                SlateGuiHelper.drawText(tr, distText, textX + mainW + 4.0F, -10.0F, distArgb, true);
            }

            if (!topEquip.isEmpty()) {
                int eqW = SlateGuiHelper.textWidth(tr, topEquip) + 8;
                SlateGlState.drawRoundedRect(-eqW * 0.5D, -24.5D, eqW, 11.0D, 3.0D, bgArgb);
                SlateGuiHelper.drawCenteredText(tr, topEquip, 0.0F, -23.0F, 0xFFFFFFFF, true);
            }
        } finally {
            GL11.glPopMatrix();
        }
    }
}
