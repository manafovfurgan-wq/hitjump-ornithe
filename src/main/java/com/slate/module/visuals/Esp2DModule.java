package com.slate.module.visuals;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlateGlState;
import com.slate.render.SlateWorldUtil;
import com.slate.ui.SlateTheme;
import net.minecraft.client.Minecraft;

import java.util.List;

public class Esp2DModule extends Module {
    public final Setting.ModeSetting boxStyle = register(new Setting.ModeSetting(
            "style", "Box Style", "Full flat 2D square or clean corner brackets.",
            "Visual", 0, "Flat Square", "Corner Brackets"
    ));
    public final Setting.ColorSetting boxColor = register(new Setting.ColorSetting(
            "color", "Box Color", "Primary color, opacity, and chroma for the 2D flat box.",
            "Visual", 0x2DD4BF, 95, false
    ));
    public final Setting.NumberSetting thickness = register(new Setting.NumberSetting(
            "thickness", "Line Thickness", "Stroke width of the 2D ESP box.",
            "Visual", 1.0D, 4.0D, 1.5D, 0.25D, "px"
    ));
    public final Setting.BoolSetting darkOutline = register(new Setting.BoolSetting(
            "outline", "Crisp Dark Outline", "Draws a thin dark outer border so the 2D box pops on bright maps.",
            "Visual", true
    ));
    public final Setting.BoolSetting fillBox = register(new Setting.BoolSetting(
            "fill", "Box Fill", "Adds a subtle translucent fill inside the 2D square.",
            "Visual", false
    ));
    public final Setting.NumberSetting fillOpacity = register(new Setting.NumberSetting(
            "fill_opacity", "Fill Opacity", "Opacity of the inner 2D fill.",
            "Visual", 5.0D, 80.0D, 18.0D, 1.0D, "%"
    ));
    public final Setting.BoolSetting healthBar = register(new Setting.BoolSetting(
            "health_bar", "2D Health Bar", "Renders a sleek vertical health bar alongside each player's 2D box.",
            "Visual", true
    ));
    public final Setting.NumberSetting healthBarWidth = register(new Setting.NumberSetting(
            "hb_width", "Health Bar Width", "Width of the 2D health bar.",
            "Visual", 1.5D, 5.0D, 2.5D, 0.5D, "px"
    ));
    public final Setting.NumberSetting maxRange = register(new Setting.NumberSetting(
            "max_range", "Render Range", "Maximum distance in blocks to draw 2D ESP.",
            "Render", 8.0D, 160.0D, 72.0D, 2.0D, "m"
    ));
    public final Setting.NumberSetting minRange = register(new Setting.NumberSetting(
            "min_range", "Min Range", "Minimum distance before 2D ESP renders.",
            "Render", 0.0D, 24.0D, 0.0D, 1.0D, "m"
    ));
    public final Setting.BoolSetting showInvisibles = register(new Setting.BoolSetting(
            "invisibles", "Show Invisibles", "Include invisible players in 2D ESP.",
            "Render", false
    ));
    public final Setting.BoolSetting preview = addPreviewSetting(
            "Shows a sample flat 2D ESP + Health Bar on screen so you can tune colors and thickness."
    );

    public Esp2DModule() {
        super(
                "esp_2d",
                "2D Flat ESP",
                Category.VISUALS,
                "Flat 2D distance-scaled square and modern 2D health bar around players.",
                "ON: Projects every player's 3D bounding box onto screen space to render a razor-sharp flat 2D square that scales smoothly with distance, plus an optional modern vertical 2D health bar (green -> yellow -> red).\n" +
                "Attributes: Box Style (Flat Square / Corner Brackets), Color/Opacity/Chroma, Line Thickness, Dark Outline, Optional Fill, Health Bar width, Min/Max Render Range, Show Invisibles, and Live Preview."
        );
    }

    @Override
    public void onRender2D(Minecraft client, int screenW, int screenH, float tickDelta) {
        if (preview.get()) {
            double px = screenW * 0.22D;
            double py = screenH * 0.34D;
            drawEspBox2D(px, py, 34.0D, 64.0D, 0.78F);
        }
        if (!isEnabled() || !SlateWorldUtil.matricesValid || client == null || client.player == null) return;

        List<?> players = SlateWorldUtil.getLoadedPlayers(client);
        double maxR = maxRange.get();
        double minR = minRange.get();

        for (int i = 0; i < players.size(); i++) {
            Object ent = players.get(i);
            if (ent == null || ent == client.player || SlateWorldUtil.isEntityDead(ent)) continue;
            if (!showInvisibles.get() && SlateWorldUtil.isEntityInvisible(ent)) continue;

            double[] b = SlateWorldUtil.getEntityBounds(ent, SlateWorldUtil.lastTickDelta);
            if (b == null) continue;

            double dist = SlateWorldUtil.distanceToCam(b[6], b[7], b[8]);
            if (dist > maxR || dist < minR) continue;

            double rx0 = b[0] - SlateWorldUtil.camX, ry0 = b[1] - SlateWorldUtil.camY, rz0 = b[2] - SlateWorldUtil.camZ;
            double rx1 = b[3] - SlateWorldUtil.camX, ry1 = b[4] - SlateWorldUtil.camY, rz1 = b[5] - SlateWorldUtil.camZ;

            double[][] corners = {
                    {rx0, ry0, rz0}, {rx1, ry0, rz0}, {rx0, ry0, rz1}, {rx1, ry0, rz1},
                    {rx0, ry1, rz0}, {rx1, ry1, rz0}, {rx0, ry1, rz1}, {rx1, ry1, rz1}
            };

            double minSX = Double.MAX_VALUE, minSY = Double.MAX_VALUE;
            double maxSX = -Double.MAX_VALUE, maxSY = -Double.MAX_VALUE;
            boolean anyVisible = false;

            for (int c = 0; c < 8; c++) {
                float[] proj = SlateWorldUtil.projectToScreen(corners[c][0], corners[c][1], corners[c][2], screenW, screenH);
                if (proj == null) continue;
                anyVisible = true;
                if (proj[0] < minSX) minSX = proj[0];
                if (proj[1] < minSY) minSY = proj[1];
                if (proj[0] > maxSX) maxSX = proj[0];
                if (proj[1] > maxSY) maxSY = proj[1];
            }

            if (!anyVisible) continue;
            double bw = maxSX - minSX;
            double bh = maxSY - minSY;
            if (bw < 2.0D || bh < 3.0D || bw > screenW * 1.4D || bh > screenH * 1.4D) continue;

            float hp = SlateWorldUtil.getEntityHealth(ent);
            float hpFrac = (hp < 0.0F) ? 1.0F : Math.max(0.0F, Math.min(1.0F, hp / 20.0F));
            drawEspBox2D(minSX, minSY, bw, bh, hpFrac);
        }
    }

    private void drawEspBox2D(double x, double y, double w, double h, float hpFrac) {
        int mainArgb = boxColor.resolveArgb(0.0F);
        int alphaByte = (mainArgb >>> 24) & 0xFF;
        if (alphaByte <= 2) return;

        double t = thickness.get();

        // Optional inner translucent fill
        if (fillBox.get()) {
            int fillA = Math.round((fillOpacity.getFloat() / 100.0F) * alphaByte);
            SlateGlState.drawRect(x, y, w, h, (fillA << 24) | (mainArgb & 0xFFFFFF));
        }

        if (boxStyle.getIndex() == 0) {
            // Flat 2D Square
            if (darkOutline.get()) {
                int outA = Math.min(220, alphaByte);
                int outCol = (outA << 24);
                drawHollowRect(x - 1.0D, y - 1.0D, w + 2.0D, h + 2.0D, t + 1.5D, outCol);
            }
            drawHollowRect(x, y, w, h, t, mainArgb);
        } else {
            // Corner Brackets
            double armW = Math.max(3.0D, w * 0.26D);
            double armH = Math.max(4.0D, h * 0.22D);
            if (darkOutline.get()) {
                drawCornerBrackets(x - 0.5D, y - 0.5D, w + 1.0D, h + 1.0D, armW + 1.0D, armH + 1.0D, t + 1.5D, (Math.min(210, alphaByte) << 24));
            }
            drawCornerBrackets(x, y, w, h, armW, armH, t, mainArgb);
        }

        // Modern 2D Vertical Health Bar on the left side of the box
        if (healthBar.get()) {
            double hbW = healthBarWidth.get();
            double hbX = x - hbW - 3.5D;
            SlateGlState.drawRect(hbX - 0.8D, y - 0.8D, hbW + 1.6D, h + 1.6D, (Math.min(185, alphaByte) << 24) | 0x0B0E14);

            double filledH = Math.max(1.0D, h * hpFrac);
            int hpRgb = resolveHealthRgb(hpFrac);
            SlateGlState.drawRect(hbX, y + (h - filledH), hbW, filledH, (alphaByte << 24) | hpRgb);
        }
    }

    private static void drawHollowRect(double x, double y, double w, double h, double t, int argb) {
        SlateGlState.drawRect(x, y, w, t, argb);                 // Top
        SlateGlState.drawRect(x, y + h - t, w, t, argb);         // Bottom
        SlateGlState.drawRect(x, y + t, t, Math.max(0, h - t * 2), argb);         // Left
        SlateGlState.drawRect(x + w - t, y + t, t, Math.max(0, h - t * 2), argb); // Right
    }

    private static void drawCornerBrackets(double x, double y, double w, double h, double aw, double ah, double t, int argb) {
        // Top-left
        SlateGlState.drawRect(x, y, aw, t, argb);
        SlateGlState.drawRect(x, y, t, ah, argb);
        // Top-right
        SlateGlState.drawRect(x + w - aw, y, aw, t, argb);
        SlateGlState.drawRect(x + w - t, y, t, ah, argb);
        // Bottom-left
        SlateGlState.drawRect(x, y + h - t, aw, t, argb);
        SlateGlState.drawRect(x, y + h - ah, t, ah, argb);
        // Bottom-right
        SlateGlState.drawRect(x + w - aw, y + h - t, aw, t, argb);
        SlateGlState.drawRect(x + w - t, y + h - ah, t, ah, argb);
    }

    private static int resolveHealthRgb(float frac) {
        if (frac >= 0.5F) {
            return SlateTheme.blendRgb(0xFACC15, 0x4ADE80, (frac - 0.5F) * 2.0F);
        }
        return SlateTheme.blendRgb(0xEF4444, 0xFACC15, frac * 2.0F);
    }
}
