package com.slate.module.visuals;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlateGlState;
import com.slate.render.SlateWorldUtil;
import com.slate.ui.SlateGuiHelper;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;

import java.util.List;

public class TeammateLocatorModule extends Module {
    public final Setting.BoolSetting useTeamColor = register(new Setting.BoolSetting(
            "team_color", "Use Team Color", "Automatically colors the overhead icon to match your team color.",
            "Visual", true
    ));
    public final Setting.ColorSetting customColor = register(new Setting.ColorSetting(
            "color", "Icon Color", "Fallback/custom color, opacity, and chroma for teammate markers.",
            "Visual", 0x4ADE80, 95, false
    ));
    public final Setting.NumberSetting iconSize = register(new Setting.NumberSetting(
            "size", "Icon Size", "Scale of the diamond chevron marker above teammates.",
            "Visual", 6.0D, 20.0D, 10.0D, 1.0D, "px"
    ));
    public final Setting.BoolSetting showDistance = register(new Setting.BoolSetting(
            "distance", "Show Distance", "Displays the teammate's distance in meters beneath the marker.",
            "Visual", true
    ));
    public final Setting.NumberSetting maxRange = register(new Setting.NumberSetting(
            "range", "Render Range", "Maximum distance to show teammate locator markers.",
            "Render", 16.0D, 250.0D, 160.0D, 8.0D, "m"
    ));
    public final Setting.BoolSetting preview = addPreviewSetting(
            "Shows a sample overhead teammate marker on screen so you can adjust icon size and color."
    );

    public TeammateLocatorModule() {
        super(
                "teammate_locator",
                "Teammate Locator",
                Category.VISUALS,
                "Clean through-blocks overhead marker and distance indicator above teammates.",
                "ON: Identifies teammates by matching formatted scoreboard team color codes and renders a crisp, through-blocks diamond chevron and optional distance readout right above each teammate's head."
        );
    }

    @Override
    public void onRender2D(Minecraft client, int screenW, int screenH, float tickDelta) {
        Object tr = SlateGuiHelper.getTextRenderer(client);
        int baseArgb = customColor.resolveArgb(0.0F);
        int alpha = (baseArgb >>> 24) & 0xFF;
        double sz = iconSize.get();

        if (preview.get()) {
            drawOverheadMarker(tr, screenW * 0.56F, screenH * 0.34F, sz, baseArgb, showDistance.get() ? "24m" : "");
        }

        if (!isEnabled() || !SlateWorldUtil.matricesValid || client == null || client.player == null) return;

        List<?> players = SlateWorldUtil.getLoadedPlayers(client);
        double maxR = maxRange.get();
        char selfTeamCode = SlateWorldUtil.getTeamColorCode(client.player);

        for (int i = 0; i < players.size(); i++) {
            Object p = players.get(i);
            if (p == null || p == client.player || SlateWorldUtil.isEntityDead(p)) continue;
            if (!SlateWorldUtil.areTeammates(client.player, p)) continue;

            double[] b = SlateWorldUtil.getEntityBounds(p, SlateWorldUtil.lastTickDelta);
            if (b == null) continue;
            double dist = SlateWorldUtil.distanceToCam(b[6], b[7], b[8]);
            if (dist > maxR) continue;

            float[] proj = SlateWorldUtil.projectToScreen(
                    b[6] - SlateWorldUtil.camX,
                    (b[4] + 0.65D) - SlateWorldUtil.camY,
                    b[8] - SlateWorldUtil.camZ,
                    screenW, screenH
            );
            if (proj == null) continue;

            int rgb = (useTeamColor.get() && selfTeamCode != 0)
                    ? SlateWorldUtil.mcColorCodeToRgb(selfTeamCode, baseArgb & 0xFFFFFF)
                    : (baseArgb & 0xFFFFFF);
            int markerArgb = (alpha << 24) | rgb;
            String distStr = showDistance.get() ? (Math.round(dist) + "m") : "";
            drawOverheadMarker(tr, proj[0], proj[1], sz, markerArgb, distStr);
        }
    }

    private static void drawOverheadMarker(Object tr, float cx, float cy, double sz, int argb, String distText) {
        double half = sz * 0.55D;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        // Dark crisp outer diamond
        int a = (argb >>> 24) & 0xFF;
        SlateGlState.setColor((Math.min(220, a) << 24) | 0x090C12);
        GL11.glBegin(GL11.GL_POLYGON);
        GL11.glVertex2d(cx, cy - half - 1.5D);
        GL11.glVertex2d(cx + half + 1.5D, cy);
        GL11.glVertex2d(cx, cy + half + 1.5D);
        GL11.glVertex2d(cx - half - 1.5D, cy);
        GL11.glEnd();

        // Colored inner diamond
        SlateGlState.setColor(argb);
        GL11.glBegin(GL11.GL_POLYGON);
        GL11.glVertex2d(cx, cy - half);
        GL11.glVertex2d(cx + half, cy);
        GL11.glVertex2d(cx, cy + half);
        GL11.glVertex2d(cx - half, cy);
        GL11.glEnd();

        GL11.glEnable(GL11.GL_TEXTURE_2D);

        if (tr != null && !distText.isEmpty()) {
            SlateGuiHelper.drawCenteredText(tr, distText, cx, (float) (cy + half + 3.0D), argb, true);
        }
    }
}
