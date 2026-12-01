package com.slate.module.hud;

import com.slate.core.Setting;
import com.slate.core.SlateGlState;
import com.slate.core.SlatePlayerUtil;
import com.slate.hud.HudModule;
import com.slate.render.SlateWorldUtil;
import com.slate.ui.SlateTheme;
import net.minecraft.client.Minecraft;

public class PaperDollModule extends HudModule {
    public final Setting.ModeSetting displayMode = register(new Setting.ModeSetting(
            "mode", "Display Mode", "Bedrock Dynamic only fades in while moving, sprinting, sneaking, or jumping.",
            "General", 0, "Bedrock Dynamic", "Always On"
    ));
    public final Setting.ColorSetting silhouetteColor = register(new Setting.ColorSetting(
            "body_color", "Model Accent", "Color, opacity, and chroma for the minimalist Paper Doll figure.",
            "Visual", 0x2DD4BF, 95, false
    ));

    private float visAlpha = 0.0F;
    private float walkCycle = 0.0F;

    public PaperDollModule() {
        super(
                "hud_paperdoll",
                "Paper Doll",
                "Minimalist Bedrock-style mini-player HUD that animates with your movement.",
                "ON: Renders a clean, zero-GL-leak animated mini-player silhouette showing sprint, sneak, jump, and walking limb motion.\n" +
                "Bedrock Dynamic mode smoothly fades in when you move and fades out when standing still.",
                390, 48
        );
    }

    @Override
    protected int[] renderContent(Minecraft client, Object tr, boolean previewMode) {
        int w = 32;
        int h = 46;

        boolean moving = false;
        boolean sneaking = false;
        boolean airborne = false;

        if (client != null && client.player != null) {
            double[] mot = SlateWorldUtil.getEntityMotion(client.player);
            double horiz = Math.sqrt(mot[0] * mot[0] + mot[2] * mot[2]);
            moving = horiz > 0.02D || SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_FORWARD);
            sneaking = SlatePlayerUtil.isSneaking(client.player);
            airborne = !SlatePlayerUtil.isOnGround(client.player);
        }

        boolean shouldShow = previewMode || displayMode.getIndex() == 1 || moving || sneaking || airborne;
        visAlpha = SlateTheme.approach(visAlpha, shouldShow ? 1.0F : 0.0F, 10.0F);
        if (visAlpha <= 0.03F) return new int[]{w, h};

        if (moving || previewMode) {
            walkCycle += SlateTheme.dt() * (airborne ? 4.0F : 9.5F);
        }

        drawStyledPanel(w, h);

        int raw = silhouetteColor.resolveArgb(0.0F);
        int a = Math.round(((raw >>> 24) & 0xFF) * visAlpha);
        int bodyCol = (a << 24) | (raw & 0xFFFFFF);
        int darkCol = (Math.round(a * 0.65F) << 24) | 0x0F172A;

        double cx = w * 0.5D;
        double crouchY = sneaking ? 4.0D : 0.0D;
        double swing = (moving || previewMode) ? Math.sin(walkCycle) * 3.5D : 0.0D;

        // Head
        SlateGlState.drawRoundedRect(cx - 5.0D, 6.0D + crouchY, 10.0D, 10.0D, 2.0D, bodyCol);
        // Eyes
        SlateGlState.drawRect(cx - 3.0D, 10.0D + crouchY, 2.0D, 2.0D, darkCol);
        SlateGlState.drawRect(cx + 1.0D, 10.0D + crouchY, 2.0D, 2.0D, darkCol);

        // Torso
        SlateGlState.drawRoundedRect(cx - 5.0D, 17.5D + crouchY, 10.0D, 13.0D, 1.5D, bodyCol);

        // Arms (animated swing)
        SlateGlState.drawRoundedRect(cx - 9.0D, 17.5D + crouchY + swing * 0.45D, 3.2D, 11.5D, 1.0D, bodyCol);
        SlateGlState.drawRoundedRect(cx + 5.8D, 17.5D + crouchY - swing * 0.45D, 3.2D, 11.5D, 1.0D, bodyCol);

        // Legs (animated stride)
        SlateGlState.drawRoundedRect(cx - 4.5D, 31.5D + crouchY - swing * 0.5D, 3.8D, 10.5D - crouchY * 0.4D, 1.0D, bodyCol);
        SlateGlState.drawRoundedRect(cx + 0.7D, 31.5D + crouchY + swing * 0.5D, 3.8D, 10.5D - crouchY * 0.4D, 1.0D, bodyCol);

        return new int[]{w, h};
    }
}
