package com.slate.module.hud;

import com.slate.core.Setting;
import com.slate.hud.HudModule;
import com.slate.hud.SlateHudRenderer;
import com.slate.ui.SlateGuiHelper;
import net.minecraft.client.Minecraft;

public class FpsModule extends HudModule {
    public final Setting.ModeSetting format = register(new Setting.ModeSetting(
            "format", "Display Format", "Formatting style for the FPS HUD counter.",
            "Visual", 0, "144 FPS", "[144 FPS]", "FPS: 144"
    ));
    public final Setting.BoolSetting spoofEnabled = register(new Setting.BoolSetting(
            "spoof_on", "FPS Spoof", "Allows the FPS counter to display boosted/spoofed FPS values.",
            "Advanced", false
    ));
    public final Setting.ModeSetting spoofMode = register(new Setting.ModeSetting(
            "spoof_mode", "Spoof Mode", "Multiply real FPS, Add a flat boost, or enforce a Minimum Floor.",
            "Advanced", 0, "Multiply", "Add Flat", "Minimum Floor"
    ));
    public final Setting.NumberSetting spoofMultiplier = register(new Setting.NumberSetting(
            "spoof_mult", "Spoof Multiplier", "Multiplier applied to real FPS in Multiply mode.",
            "Advanced", 1.1D, 6.0D, 2.0D, 0.1D, "x"
    ));
    public final Setting.NumberSetting spoofFlat = register(new Setting.NumberSetting(
            "spoof_flat", "Flat Boost / Floor", "Flat FPS added (Add Flat) or minimum displayed FPS (Minimum Floor).",
            "Advanced", 50.0D, 2000.0D, 300.0D, 25.0D, ""
    ));
    public final Setting.BoolSetting spoofNaturalWobble = register(new Setting.BoolSetting(
            "spoof_wobble", "Natural Wobble", "Adds realistic tiny frame fluctuation so spoofed FPS looks completely natural.",
            "Advanced", true
    ));

    private int cachedDisplayFps = 144;
    private long lastWobbleUpdateMs = 0L;
    private int wobbleOffset = 0;

    public FpsModule() {
        super(
                "hud_fps",
                "FPS Counter",
                "Clean customizable FPS counter with built-in FPS Spoof modes.",
                "ON: Displays live frames-per-second inside a sleek Slate.gg HUD card with customizable Subtle Background, Glow, Color/Chroma, and Drag/Resize positioning.\n" +
                "FPS Spoof: Optionally boosts displayed FPS via Multiply (e.g. 2.0x), Add Flat (+300), or Minimum Floor with realistic micro-fluctuation.",
                8, 8
        );
        setEnabled(true);
    }

    @Override
    protected int[] renderContent(Minecraft client, Object tr, boolean previewMode) {
        int real = SlateHudRenderer.getRealFps();
        int shown = computeDisplayedFps(real);

        String text;
        int f = format.getIndex();
        if (f == 1) text = "[" + shown + " FPS]";
        else if (f == 2) text = "FPS: " + shown;
        else text = shown + " FPS";

        int tw = SlateGuiHelper.textWidth(tr, text);
        int w = tw + 12;
        int h = 15;

        drawStyledPanel(w, h);
        SlateGuiHelper.drawText(tr, text, 6.0F, 3.5F, textColor.resolveArgb(0.0F), textShadow.get());
        return new int[]{w, h};
    }

    private int computeDisplayedFps(int realFps) {
        if (!spoofEnabled.get()) return realFps;
        long now = System.currentTimeMillis();
        if (spoofNaturalWobble.get() && now - lastWobbleUpdateMs > 180L) {
            lastWobbleUpdateMs = now;
            wobbleOffset = (int) Math.round(Math.sin(now * 0.017D) * 9.0D + Math.cos(now * 0.031D) * 5.0D);
        } else if (!spoofNaturalWobble.get()) {
            wobbleOffset = 0;
        }

        int m = spoofMode.getIndex();
        int res;
        if (m == 0) {
            res = (int) Math.round(realFps * spoofMultiplier.get()) + wobbleOffset;
        } else if (m == 1) {
            res = realFps + spoofFlat.getInt() + wobbleOffset;
        } else {
            res = Math.max(realFps, spoofFlat.getInt() + wobbleOffset);
        }
        cachedDisplayFps = Math.max(1, res);
        return cachedDisplayFps;
    }
}
