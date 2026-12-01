package com.slate.module.hud;

import com.slate.core.Setting;
import com.slate.core.SlateClient;
import com.slate.core.SlateGlState;
import com.slate.core.SlatePlayerUtil;
import com.slate.hud.HudModule;
import com.slate.hud.SlateHudRenderer;
import com.slate.ui.SlateGuiHelper;
import com.slate.ui.SlateTheme;
import net.minecraft.client.Minecraft;

public class KeystrokesModule extends HudModule {
    public final Setting.BoolSetting showWasd = register(new Setting.BoolSetting(
            "wasd", "Show WASD", "Displays the W, A, S, and D movement keys.",
            "Visual", true
    ));
    public final Setting.BoolSetting showMouse = register(new Setting.BoolSetting(
            "mouse", "Show LMB / RMB", "Displays Left and Right mouse buttons below WASD.",
            "Visual", true
    ));
    public final Setting.BoolSetting showCpsOnMouse = register(new Setting.BoolSetting(
            "mouse_cps", "CPS Inside LMB/RMB", "Displays live LMB and RMB CPS directly inside the mouse keycaps.",
            "Visual", true
    ));
    public final Setting.BoolSetting showSpacebar = register(new Setting.BoolSetting(
            "space", "Show Spacebar", "Displays a sleek Spacebar strip at the bottom.",
            "Visual", true
    ));
    public final Setting.ColorSetting pressedColor = register(new Setting.ColorSetting(
            "pressed_color", "Pressed Fill Color", "Highlight color & opacity when a key is pressed.",
            "Visual", 0xFFFFFF, 72, false
    ));
    public final Setting.NumberSetting fadeSpeed = register(new Setting.NumberSetting(
            "fade_speed", "Press Fade Speed", "Animation smoothness of key press/release highlights.",
            "Animation", 6.0D, 30.0D, 16.0D, 2.0D, ""
    ));

    private float aW, aA, aS, aD, aLmb, aRmb, aSpace;

    public KeystrokesModule() {
        super(
                "hud_keystrokes",
                "Keystrokes",
                "Sleek modular WASD, LMB/RMB (+CPS), and Spacebar HUD with smooth press fades.",
                "ON: Displays live pressed state for WASD, LMB/RMB (with optional live CPS), and Spacebar with 144Hz frame-delta highlight fades.\n" +
                "Matches Slate.gg's subtle translucent white panels and customizable HUD Glow.",
                8, 52
        );
    }

    @Override
    protected int[] renderContent(Minecraft client, Object tr, boolean previewMode) {
        float spd = fadeSpeed.getFloat();
        boolean dW = SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_FORWARD) || previewMode;
        boolean dA = SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_LEFT);
        boolean dS = SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_BACK);
        boolean dD = SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_RIGHT);
        boolean dL = SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_ATTACK);
        boolean dR = SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_USE);
        boolean dSp = SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_JUMP);

        aW = SlateTheme.approach(aW, dW ? 1.0F : 0.0F, spd);
        aA = SlateTheme.approach(aA, dA ? 1.0F : 0.0F, spd);
        aS = SlateTheme.approach(aS, dS ? 1.0F : 0.0F, spd);
        aD = SlateTheme.approach(aD, dD ? 1.0F : 0.0F, spd);
        aLmb = SlateTheme.approach(aLmb, dL ? 1.0F : 0.0F, spd);
        aRmb = SlateTheme.approach(aRmb, dR ? 1.0F : 0.0F, spd);
        aSpace = SlateTheme.approach(aSpace, dSp ? 1.0F : 0.0F, spd);

        int keySize = 22;
        int gap = 2;
        int totalW = keySize * 3 + gap * 2; // 70px
        int curY = 0;

        if (showWasd.get()) {
            drawKeyCap(tr, keySize + gap, curY, keySize, keySize, "W", "", aW);
            curY += keySize + gap;
            drawKeyCap(tr, 0, curY, keySize, keySize, "A", "", aA);
            drawKeyCap(tr, keySize + gap, curY, keySize, keySize, "S", "", aS);
            drawKeyCap(tr, (keySize + gap) * 2, curY, keySize, keySize, "D", "", aD);
            curY += keySize + gap;
        }

        if (showMouse.get()) {
            int mw = (totalW - gap) / 2;
            int mh = showCpsOnMouse.get() ? 22 : 17;
            String lSub = showCpsOnMouse.get() ? (SlateHudRenderer.getLmbCps() + " CPS") : "";
            String rSub = showCpsOnMouse.get() ? (SlateHudRenderer.getRmbCps() + " CPS") : "";
            drawKeyCap(tr, 0, curY, mw, mh, "LMB", lSub, aLmb);
            drawKeyCap(tr, mw + gap, curY, totalW - mw - gap, mh, "RMB", rSub, aRmb);
            curY += mh + gap;
        }

        if (showSpacebar.get()) {
            int sh = 13;
            drawKeyCap(tr, 0, curY, totalW, sh, "", "", aSpace);
            int barCol = (aSpace > 0.5F) ? 0xFF111827 : textColor.resolveArgb(0.2F);
            SlateGlState.drawRoundedRect(14, curY + 5.5D, totalW - 28, 2.0D, 1.0D, barCol);
            curY += sh + gap;
        }

        int totalH = Math.max(16, curY - gap);
        return new int[]{totalW, totalH};
    }

    private void drawKeyCap(Object tr, double x, double y, double w, double h, String label, String sub, float pressAnim) {
        SlateClient c = SlateClient.get();
        boolean bgOn = useGlobalStyle.get() ? (showBackground.get() && c.universalHudSubtleBg) : showBackground.get();
        int baseRgb = useGlobalStyle.get() ? c.universalHudBgRgb : bgColor.resolveRgb(0.0F);
        int baseOp = useGlobalStyle.get() ? c.universalHudBgOpacity : bgColor.getOpacity();

        boolean gOn = useGlobalStyle.get() ? (glowEnabled.get() && c.universalHudGlow) : glowEnabled.get();
        int gRgb = useGlobalStyle.get() ? c.universalHudGlowRgb : glowColor.resolveRgb(0.0F);
        int gStr = useGlobalStyle.get() ? c.universalHudGlowStrength : glowStrength.getInt();
        int gOp = useGlobalStyle.get() ? c.universalHudGlowOpacity : glowColor.getOpacity();

        int pressRgb = pressedColor.resolveRgb(0.0F);
        int pressOp = pressedColor.getOpacity();

        int finalRgb = SlateTheme.blendRgb(baseRgb, pressRgb, pressAnim);
        int finalOp = Math.round(baseOp + (pressOp - baseOp) * pressAnim);

        SlateHudRenderer.drawHudCard(
                x, y, w, h, cornerRadius.get(),
                bgOn || pressAnim > 0.02F, finalRgb, finalOp,
                gOn, gRgb, gStr, Math.round(gOp * (0.75F + 0.35F * pressAnim))
        );

        int txtArgb = (pressAnim > 0.55F && finalRgb == 0xFFFFFF) ? 0xFF111827 : textColor.resolveArgb((float) (x * 0.01D));
        boolean sh = textShadow.get() && pressAnim < 0.55F;

        if (!label.isEmpty() && !sub.isEmpty()) {
            SlateGuiHelper.drawCenteredText(tr, label, (float) (x + w * 0.5D), (float) (y + 3.0D), txtArgb, sh);
            SlateGuiHelper.drawCenteredText(tr, sub, (float) (x + w * 0.5D), (float) (y + 12.0D), txtArgb, sh);
        } else if (!label.isEmpty()) {
            SlateGuiHelper.drawCenteredText(tr, label, (float) (x + w * 0.5D), (float) (y + (h - 8.0D) * 0.5D), txtArgb, sh);
        }
    }
}
