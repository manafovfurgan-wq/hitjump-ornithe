package com.slate.module.hud;

import com.slate.core.Setting;
import com.slate.hud.HudModule;
import com.slate.hud.SlateHudRenderer;
import com.slate.ui.SlateGuiHelper;
import net.minecraft.client.Minecraft;

public class CpsModule extends HudModule {
    public final Setting.ModeSetting clickMode = register(new Setting.ModeSetting(
            "mode", "Click Display", "Choose between LMB | RMB, LMB Only, RMB Only, or Combined.",
            "Visual", 0, "LMB | RMB", "LMB Only", "RMB Only", "Combined"
    ));
    public final Setting.BoolSetting showSuffix = register(new Setting.BoolSetting(
            "suffix", "Show 'CPS' Label", "Appends 'CPS' after the click numbers.",
            "Visual", true
    ));

    public CpsModule() {
        super(
                "hud_cps",
                "CPS Counter",
                "Accurate live Left & Right mouse clicks-per-second HUD widget.",
                "ON: Measures exact LMB and RMB clicks over a rolling 1-second window at full display framerate, ideal for butterfly/drag/spam clicking.\n" +
                "Supports Subtle White BG, Universal HUD Glow, Chroma text, and drag/resize positioning in the HUD Editor.",
                8, 28
        );
    }

    @Override
    protected int[] renderContent(Minecraft client, Object tr, boolean previewMode) {
        int l = SlateHudRenderer.getLmbCps();
        int r = SlateHudRenderer.getRmbCps();
        if (previewMode && l == 0 && r == 0) { l = 14; r = 11; }

        String sfx = showSuffix.get() ? " CPS" : "";
        String text;
        int m = clickMode.getIndex();
        if (m == 1) text = l + sfx;
        else if (m == 2) text = r + sfx;
        else if (m == 3) text = (l + r) + sfx;
        else text = l + " | " + r + sfx;

        int tw = SlateGuiHelper.textWidth(tr, text);
        int w = tw + 12;
        int h = 15;

        drawStyledPanel(w, h);
        SlateGuiHelper.drawText(tr, text, 6.0F, 3.5F, textColor.resolveArgb(0.1F), textShadow.get());
        return new int[]{w, h};
    }
}
