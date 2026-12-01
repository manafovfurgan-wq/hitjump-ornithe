package com.slate.module.coach;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlateGlState;
import com.slate.render.SlateWorldUtil;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;

import java.util.List;

public class FocusArrowsModule extends Module {
    public final Setting.NumberSetting ringRadius = register(new Setting.NumberSetting(
            "radius", "Ring Radius", "Distance from your crosshair center to the directional focus arrows.",
            "Visual", 22.0D, 110.0D, 46.0D, 2.0D, "px"
    ));
    public final Setting.NumberSetting arrowSize = register(new Setting.NumberSetting(
            "size", "Arrow Size", "Size of each directional threat arrow.",
            "Visual", 4.0D, 14.0D, 7.0D, 0.5D, "px"
    ));
    public final Setting.NumberSetting maxRange = register(new Setting.NumberSetting(
            "range", "Detect Range", "Maximum distance in meters to track enemy players.",
            "Render", 12.0D, 120.0D, 56.0D, 4.0D, "m"
    ));
    public final Setting.ColorSetting arrowColor = register(new Setting.ColorSetting(
            "color", "Arrow Color", "Base color, opacity, and chroma for focus arrows.",
            "Visual", 0x38BDF8, 90, false
    ));
    public final Setting.BoolSetting dangerTint = register(new Setting.BoolSetting(
            "danger_tint", "Proximity Danger Tint", "Turns arrows bright crimson when an enemy is within 12 blocks.",
            "Visual", true
    ));
    public final Setting.BoolSetting ignoreTeammates = register(new Setting.BoolSetting(
            "ignore_teams", "Ignore Teammates", "Only points toward enemy players.",
            "Render", true
    ));
    public final Setting.BoolSetting ignoreInvisibles = register(new Setting.BoolSetting(
            "ignore_invis", "Ignore Invisibles", "Does not point toward invisible players.",
            "Render", true
    ));
    public final Setting.BoolSetting preview = addPreviewSetting(
            "Shows 3 sample crosshair focus arrows so you can tune ring radius, arrow size, and color."
    );

    public FocusArrowsModule() {
        super(
                "focus_arrows",
                "Focus Arrows",
                Category.COACH,
                "Crosshair-anchored 2D directional arrows pointing toward nearby enemies.",
                "ON: Projects nearby enemy positions onto a sleek 2D compass ring around your crosshair so you never get backstabbed while bridging or shopping.\n" +
                "Proximity Danger Tint automatically highlights close threats (<12m) in crimson."
        );
    }

    @Override
    public void onRender2D(Minecraft client, int screenW, int screenH, float tickDelta) {
        double cx = screenW * 0.5D;
        double cy = screenH * 0.5D;
        double rad = ringRadius.get();
        double sz = arrowSize.get();
        int baseArgb = arrowColor.resolveArgb(0.0F);
        int alpha = (baseArgb >>> 24) & 0xFF;

        if (preview.get()) {
            drawChevron(cx, cy, rad, sz, -0.7D, baseArgb);
            drawChevron(cx, cy, rad, sz, 1.1D, (alpha << 24) | 0xEF4444);
            drawChevron(cx, cy, rad, sz, 2.7D, baseArgb);
        }

        if (!isEnabled() || !SlateWorldUtil.matricesValid || client == null || client.player == null) return;

        double[] fwd = SlateWorldUtil.getCameraForward();
        double[] right = SlateWorldUtil.getCameraRight();
        double maxR = maxRange.get();

        List<?> players = SlateWorldUtil.getLoadedPlayers(client);
        for (int i = 0; i < players.size(); i++) {
            Object p = players.get(i);
            if (p == null || p == client.player || SlateWorldUtil.isEntityDead(p)) continue;
            if (ignoreTeammates.get() && SlateWorldUtil.areTeammates(client.player, p)) continue;
            if (ignoreInvisibles.get() && SlateWorldUtil.isEntityInvisible(p)) continue;

            double[] b = SlateWorldUtil.getEntityBounds(p, SlateWorldUtil.lastTickDelta);
            if (b == null) continue;

            double dx = b[6] - SlateWorldUtil.camX;
            double dz = b[8] - SlateWorldUtil.camZ;
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist < 1.0D || dist > maxR) continue;

            // Project horizontal vector onto camera Forward & Right basis
            double fDot = dx * fwd[0] + dz * fwd[2];
            double rDot = dx * right[0] + dz * right[2];
            double angle = Math.atan2(rDot, fDot); // 0 = straight ahead (up), +PI/2 = right

            int col = (dangerTint.get() && dist < 12.0D) ? ((alpha << 24) | 0xEF4444) : baseArgb;
            drawChevron(cx, cy, rad, sz, angle, col);
        }
    }

    private static void drawChevron(double cx, double cy, double rad, double sz, double angleRad, int argb) {
        if (((argb >>> 24) & 0xFF) <= 2) return;
        double ux = Math.sin(angleRad);
        double uy = -Math.cos(angleRad);
        double px = -uy;
        double py = ux;

        double tipX = cx + ux * (rad + sz);
        double tipY = cy + uy * (rad + sz);
        double leftX = cx + ux * rad - px * (sz * 0.65D);
        double leftY = cy + uy * rad - py * (sz * 0.65D);
        double rightX = cx + ux * rad + px * (sz * 0.65D);
        double rightY = cy + uy * rad + py * (sz * 0.65D);

        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        SlateGlState.setColor(argb);
        GL11.glBegin(GL11.GL_TRIANGLES);
        GL11.glVertex2d(tipX, tipY);
        GL11.glVertex2d(leftX, leftY);
        GL11.glVertex2d(rightX, rightY);
        GL11.glEnd();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }
}
