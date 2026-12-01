package com.slate.hud;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlateClient;
import com.slate.manager.ProfileManager;
import com.slate.ui.SlateGuiHelper;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;

public abstract class HudModule extends Module {
    public final int defaultX;
    public final int defaultY;

    public float hudX;
    public float hudY;
    public float hudScale = 1.0F;
    public int lastUnscaledW = 60;
    public int lastUnscaledH = 16;

    public final Setting.BoolSetting useGlobalStyle;
    public final Setting.BoolSetting showBackground;
    public final Setting.ColorSetting bgColor;
    public final Setting.BoolSetting glowEnabled;
    public final Setting.ColorSetting glowColor;
    public final Setting.NumberSetting glowStrength;
    public final Setting.NumberSetting cornerRadius;
    public final Setting.ColorSetting textColor;
    public final Setting.BoolSetting textShadow;
    public final Setting.BoolSetting preview;

    protected HudModule(String id, String name, String shortInfo, String detailedInfo, int defX, int defY) {
        super(id, name, Category.HUD, shortInfo, detailedInfo);
        this.defaultX = defX;
        this.defaultY = defY;
        this.hudX = defX;
        this.hudY = defY;

        this.useGlobalStyle = register(new Setting.BoolSetting(
                "global_style", "Sync Global HUD Style", "Uses UI & Theme's Universal Subtle White BG & HUD Glow. Turn OFF to customize this widget separately.",
                "HUD", true
        ));
        this.showBackground = register(new Setting.BoolSetting(
                "bg_on", "Show Background", "Toggle the subtle translucent panel behind this HUD widget.",
                "HUD", true
        ));
        this.bgColor = register(new Setting.ColorSetting(
                "bg_color", "Background Color", "Custom panel color & opacity (defaults to subtle translucent white).",
                "HUD", 0xFFFFFF, 16, false
        ));
        this.glowEnabled = register(new Setting.BoolSetting(
                "glow_on", "HUD Glow", "Adds a soft customizable glow halo around this HUD widget.",
                "HUD", true
        ));
        this.glowColor = register(new Setting.ColorSetting(
                "glow_color", "Glow Color", "Custom glow color, opacity, and chroma for this widget.",
                "HUD", 0xFFFFFF, 45, false
        ));
        this.glowStrength = register(new Setting.NumberSetting(
                "glow_str", "Glow Strength", "Spread radius of the HUD glow.",
                "HUD", 1.0D, 5.0D, 2.0D, 1.0D, ""
        ));
        this.cornerRadius = register(new Setting.NumberSetting(
                "radius", "Corner Radius", "Rounded corner radius of the HUD panel.",
                "HUD", 0.0D, 9.0D, 4.0D, 0.5D, "px"
        ));
        this.textColor = register(new Setting.ColorSetting(
                "text_color", "Text Color", "Primary text color, opacity, and chroma.",
                "Visual", 0xFFFFFF, 100, false
        ));
        this.textShadow = register(new Setting.BoolSetting(
                "shadow", "Text Shadow", "Draws a crisp drop shadow under HUD text.",
                "Visual", true
        ));
        this.preview = addPreviewSetting("Shows this HUD element live on screen while customizing.");
    }

    public void loadHudLayout() {
        int[] saved = ProfileManager.get().hudLayouts.get(this.id);
        if (saved != null && saved.length >= 2) {
            this.hudX = saved[0];
            this.hudY = saved[1];
            if (saved.length >= 3) {
                this.hudScale = Math.max(0.5F, Math.min(2.2F, saved[2] / 100.0F));
            }
        }
    }

    public void saveHudLayout() {
        ProfileManager.get().hudLayouts.put(this.id, new int[]{
                Math.round(hudX), Math.round(hudY), Math.round(hudScale * 100.0F)
        });
    }

    public void resetHudLayout() {
        this.hudX = this.defaultX;
        this.hudY = this.defaultY;
        this.hudScale = 1.0F;
        saveHudLayout();
    }

    public float getScaledWidth() {
        return Math.max(12.0F, lastUnscaledW * hudScale);
    }

    public float getScaledHeight() {
        return Math.max(10.0F, lastUnscaledH * hudScale);
    }

    public void clampToScreen(int screenW, int screenH) {
        float maxX = Math.max(2.0F, screenW - getScaledWidth() - 2.0F);
        float maxY = Math.max(2.0F, screenH - getScaledHeight() - 2.0F);
        if (hudX < 2.0F) hudX = 2.0F;
        if (hudX > maxX) hudX = maxX;
        if (hudY < 2.0F) hudY = 2.0F;
        if (hudY > maxY) hudY = maxY;
    }

    protected void drawStyledPanel(double w, double h) {
        SlateClient c = SlateClient.get();
        boolean bgOn;
        int bgRgb, bgOp;
        boolean gOn;
        int gRgb, gStr, gOp;

        if (useGlobalStyle.get()) {
            bgOn = showBackground.get() && c.universalHudSubtleBg;
            bgRgb = c.universalHudBgRgb;
            bgOp = c.universalHudBgOpacity;
            gOn = glowEnabled.get() && c.universalHudGlow;
            gRgb = c.universalHudGlowRgb;
            gStr = c.universalHudGlowStrength;
            gOp = c.universalHudGlowOpacity;
        } else {
            bgOn = showBackground.get();
            bgRgb = bgColor.resolveRgb(0.0F);
            bgOp = bgColor.getOpacity();
            gOn = glowEnabled.get();
            gRgb = glowColor.resolveRgb(0.0F);
            gStr = glowStrength.getInt();
            gOp = glowColor.getOpacity();
        }

        SlateHudRenderer.drawHudCard(
                0.0D, 0.0D, w, h, cornerRadius.get(),
                bgOn, bgRgb, bgOp,
                gOn, gRgb, gStr, gOp
        );
    }

    @Override
    public void onRender2D(Minecraft client, int screenW, int screenH, float tickDelta) {
        if (!isEnabled() && !preview.get()) return;
        loadHudLayoutIfNeeded();
        clampToScreen(screenW, screenH);
        renderHudAtCurrentPos(client, SlateGuiHelper.getTextRenderer(client), preview.get() && !isEnabled());
    }

    private boolean layoutLoadedOnce = false;

    public void loadHudLayoutIfNeeded() {
        if (!layoutLoadedOnce) {
            layoutLoadedOnce = true;
            loadHudLayout();
        }
    }

    public void renderHudAtCurrentPos(Minecraft client, Object tr, boolean previewMode) {
        if (client == null || tr == null) return;
        GL11.glPushMatrix();
        GL11.glTranslatef(hudX, hudY, 0.0F);
        GL11.glScalef(hudScale, hudScale, 1.0F);
        try {
            int[] dims = renderContent(client, tr, previewMode);
            if (dims != null && dims.length >= 2) {
                this.lastUnscaledW = Math.max(12, dims[0]);
                this.lastUnscaledH = Math.max(10, dims[1]);
            }
        } finally {
            GL11.glPopMatrix();
        }
    }

    /** Subclasses draw relative to (0, 0) and return [unscaledWidth, unscaledHeight]. */
    protected abstract int[] renderContent(Minecraft client, Object tr, boolean previewMode);
}
