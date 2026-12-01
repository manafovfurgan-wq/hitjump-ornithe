package com.slate.module.visuals;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlateGlState;
import com.slate.render.SlateWorldUtil;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;

public class BlockOverlayModule extends Module {
    public final Setting.BoolSetting outlineEnabled = register(new Setting.BoolSetting(
            "outline_on", "Block Outline", "Draws a custom outline around the targeted block.",
            "Visual", true
    ));
    public final Setting.ColorSetting outlineColor = register(new Setting.ColorSetting(
            "outline_color", "Outline Color", "Color, opacity, and chroma of the block outline.",
            "Visual", 0x2DD4BF, 95, false
    ));
    public final Setting.NumberSetting outlineWidth = register(new Setting.NumberSetting(
            "outline_width", "Outline Thickness", "Line thickness of the block outline.",
            "Visual", 1.0D, 6.0D, 2.2D, 0.2D, "px"
    ));
    public final Setting.BoolSetting fillEnabled = register(new Setting.BoolSetting(
            "fill_on", "Block Overlay Fill", "Fills the targeted block or block face with translucent color.",
            "Visual", true
    ));
    public final Setting.ColorSetting fillColor = register(new Setting.ColorSetting(
            "fill_color", "Fill Color", "Color, opacity, and chroma of the block overlay fill.",
            "Visual", 0x2DD4BF, 26, false
    ));
    public final Setting.ModeSetting displayMode = register(new Setting.ModeSetting(
            "display_mode", "Overlay Mode", "Render across the Full Block or only the Targeted Face.",
            "Render", 0, "Full Block", "Targeted Face"
    ));
    public final Setting.BoolSetting throughBlocks = register(new Setting.BoolSetting(
            "through_blocks", "Through Blocks", "Allow the custom block outline & overlay to render through foreground blocks.",
            "Render", false
    ));
    public final Setting.BoolSetting glow = register(new Setting.BoolSetting(
            "glow", "Block Glow", "Adds a subtle additive glow around the targeted block.",
            "Visual", false
    ));
    public final Setting.NumberSetting glowOpacity = register(new Setting.NumberSetting(
            "glow_op", "Glow Opacity", "Opacity of the block glow shell.",
            "Visual", 5.0D, 100.0D, 40.0D, 5.0D, "%"
    ));
    public final Setting.BoolSetting preview = addPreviewSetting(
            "Previews the custom block overlay right beneath your feet even when aiming at the sky."
    );

    public BlockOverlayModule() {
        super(
                "block_overlay",
                "Block Overlay",
                Category.VISUALS,
                "Custom block outline & fill overlay with Full Block / Face mode and Through-Blocks.",
                "ON: Enhances the block currently under your crosshair with customizable Outline Thickness, Outline Color/Opacity/Chroma, Translucent Fill, Full Block vs Targeted Face mode, Through-Blocks toggle, and optional Glow."
        );
    }

    @Override
    public void onRender3D(Minecraft client, float tickDelta, double camX, double camY, double camZ) {
        if (!isEnabled() && !preview.get()) return;
        if (client == null || client.player == null) return;

        int[] hit = SlateWorldUtil.getCrosshairBlockHit(client);
        if (hit == null && preview.get()) {
            hit = new int[]{(int) Math.floor(camX), (int) Math.floor(camY) - 1, (int) Math.floor(camZ), 1};
        }
        if (hit == null) return;

        double pad = 0.0025D;
        double x0 = hit[0] - camX - pad;
        double y0 = hit[1] - camY - pad;
        double z0 = hit[2] - camZ - pad;
        double x1 = hit[0] + 1.0D - camX + pad;
        double y1 = hit[1] + 1.0D - camY + pad;
        double z1 = hit[2] + 1.0D - camZ + pad;
        int face = hit[3];
        boolean xray = throughBlocks.get();

        if (glow.get()) {
            SlateWorldUtil.drawBoxGlow3D(x0, y0, z0, x1, y1, z1, outlineColor.resolveRgb(0.0F),
                    2, glowOpacity.getInt(), xray);
        }

        if (displayMode.getIndex() == 0) {
            // Full Block
            if (fillEnabled.get()) {
                SlateWorldUtil.drawBoxFilled3D(x0, y0, z0, x1, y1, z1, fillColor.resolveArgb(0.0F), xray);
            }
            if (outlineEnabled.get()) {
                SlateWorldUtil.drawBoxWireframe3D(x0, y0, z0, x1, y1, z1,
                        outlineWidth.getFloat(), outlineColor.resolveArgb(0.0F), xray);
            }
        } else {
            // Targeted Face only
            drawSingleFace(x0, y0, z0, x1, y1, z1, face, xray);
        }
    }

    private void drawSingleFace(double x0, double y0, double z0, double x1, double y1, double z1, int face, boolean xray) {
        double[][] v;
        switch (face) {
            case 0: v = new double[][]{{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}}; break; // DOWN
            case 1: v = new double[][]{{x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}}; break; // UP
            case 2: v = new double[][]{{x0, y0, z0}, {x0, y1, z0}, {x1, y1, z0}, {x1, y0, z0}}; break; // NORTH
            case 3: v = new double[][]{{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}}; break; // SOUTH
            case 4: v = new double[][]{{x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}}; break; // WEST
            default: v = new double[][]{{x1, y0, z0}, {x1, y1, z0}, {x1, y1, z1}, {x1, y0, z1}}; break; // EAST
        }

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LINE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDepthMask(false);
            if (xray) GL11.glDisable(GL11.GL_DEPTH_TEST);
            else GL11.glEnable(GL11.GL_DEPTH_TEST);

            if (fillEnabled.get()) {
                SlateGlState.setColor(fillColor.resolveArgb(0.0F));
                GL11.glBegin(GL11.GL_QUADS);
                for (int i = 0; i < 4; i++) GL11.glVertex3d(v[i][0], v[i][1], v[i][2]);
                GL11.glEnd();
            }
            if (outlineEnabled.get()) {
                GL11.glEnable(GL11.GL_LINE_SMOOTH);
                GL11.glLineWidth(outlineWidth.getFloat());
                SlateGlState.setColor(outlineColor.resolveArgb(0.0F));
                GL11.glBegin(GL11.GL_LINE_LOOP);
                for (int i = 0; i < 4; i++) GL11.glVertex3d(v[i][0], v[i][1], v[i][2]);
                GL11.glEnd();
            }
        } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopAttrib();
        }
    }
}
