package com.slate.module.hud;

import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlateClient;
import com.slate.core.SlateGlState;
import com.slate.hud.HudModule;
import com.slate.hud.SlateHudRenderer;
import com.slate.ui.SlateGuiHelper;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class ParodyHudModule extends HudModule {
    public final Setting.ModeSetting contentMode = register(new Setting.ModeSetting(
            "content", "List Mode", "Show funny Parody Lines or your real Active Slate.gg Modules.",
            "General", 0, "Parody Lines", "Active Modules"
    ));
    public final Setting.TextSetting customLines = register(new Setting.TextSetting(
            "lines", "Parody Lines (comma)", "Comma-separated custom parody names shown in Parody Lines mode.",
            "General", "WorseHitreg,SkillToggled,UnsafeWalk,MissAssist,AntiCombo,RealLag", 120
    ));
    public final Setting.BoolSetting showHeader = register(new Setting.BoolSetting(
            "header", "Show Watermark Header", "Displays 'Slate.gg' above the gradient list.",
            "Visual", true
    ));
    public final Setting.BoolSetting sortByWidth = register(new Setting.BoolSetting(
            "sort_width", "Sort by Text Width", "Sorts entries longest-to-shortest for the classic clean staircase look.",
            "Visual", true
    ));
    public final Setting.ModeSetting alignSide = register(new Setting.ModeSetting(
            "align", "Text Alignment", "Left-aligned or Right-aligned staircase.",
            "Visual", 0, "Left", "Right"
    ));
    public final Setting.ModeSetting gradientStops = register(new Setting.ModeSetting(
            "stops", "Gradient Colors", "Choose a smooth 2-Color, 3-Color, or 4-Color animated gradient.",
            "Visual", 1, "2 Colors", "3 Colors", "4 Colors"
    ));
    public final Setting.ColorSetting color1 = register(new Setting.ColorSetting(
            "c1", "Gradient Color 1", "First gradient color stop.",
            "Visual", 0xF472B6, 100, false
    ));
    public final Setting.ColorSetting color2 = register(new Setting.ColorSetting(
            "c2", "Gradient Color 2", "Second gradient color stop.",
            "Visual", 0x818CF8, 100, false
    ));
    public final Setting.ColorSetting color3 = register(new Setting.ColorSetting(
            "c3", "Gradient Color 3", "Third gradient color stop (used in 3 & 4 Color modes).",
            "Visual", 0x38BDF8, 100, false
    ));
    public final Setting.ColorSetting color4 = register(new Setting.ColorSetting(
            "c4", "Gradient Color 4", "Fourth gradient color stop (used in 4 Color mode).",
            "Visual", 0x2DD4BF, 100, false
    ));
    public final Setting.NumberSetting gradientSpeed = register(new Setting.NumberSetting(
            "grad_speed", "Gradient Speed", "Animation speed of the flowing multi-color gradient.",
            "Animation", 0.2D, 3.0D, 1.0D, 0.1D, "x"
    ));

    public ParodyHudModule() {
        super(
                "hud_parody",
                "Gradient Text GUI",
                "2, 3, or 4-color animated gradient Parody HUD / Active Module list.",
                "ON: Renders a Vape-inspired flowing 2, 3, or 4-color gradient Text GUI featuring either your custom funny Parody Lines (WorseHitreg, SkillToggled, UnsafeWalk, etc.) or your live active Slate.gg modules, sorted cleanly by text width.",
                8, 6
        );
    }

    @Override
    protected int[] renderContent(Minecraft client, final Object tr, boolean previewMode) {
        List<String> lines = new ArrayList<String>();
        if (contentMode.getIndex() == 0) {
            String raw = customLines.getOrDefault();
            String[] parts = raw.split(",");
            for (int i = 0; i < parts.length; i++) {
                String s = parts[i].trim();
                if (!s.isEmpty()) lines.add(s);
            }
        } else {
            List<Module> mods = SlateClient.get().getModules();
            for (int i = 0; i < mods.size(); i++) {
                Module m = mods.get(i);
                if (m.isEnabled() && m != this) {
                    String sfx = m.getHudSuffix();
                    lines.add(sfx.isEmpty() ? m.name : (m.name + " " + sfx));
                }
            }
            if (lines.isEmpty() && previewMode) {
                lines.add("2D Flat ESP");
                lines.add("Hitboxes & Square");
                lines.add("AutoClicker 11-15 CPS");
            }
        }

        if (sortByWidth.get()) {
            Collections.sort(lines, new Comparator<String>() {
                @Override
                public int compare(String a, String b) {
                    return Integer.compare(SlateGuiHelper.textWidth(tr, b), SlateGuiHelper.textWidth(tr, a));
                }
            });
        }

        int maxW = showHeader.get() ? SlateGuiHelper.textWidth(tr, SlateClient.CLIENT_NAME) : 20;
        for (int i = 0; i < lines.size(); i++) {
            maxW = Math.max(maxW, SlateGuiHelper.textWidth(tr, lines.get(i)));
        }

        int[] palette = buildPalette();
        float spd = gradientSpeed.getFloat();
        boolean right = (alignSide.getIndex() == 1);

        int padX = 5;
        int totalW = maxW + padX * 2;
        int curY = 2;

        if (showHeader.get()) {
            int hw = SlateGuiHelper.textWidth(tr, SlateClient.CLIENT_NAME);
            float hx = right ? (totalW - hw - padX) : padX;
            SlateHudRenderer.drawGradientText(tr, SlateClient.CLIENT_NAME, hx, curY, palette, spd, 0.0F, textShadow.get());
            curY += 12;
        }

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            int lw = SlateGuiHelper.textWidth(tr, line);
            float lx = right ? (totalW - lw - padX) : padX;

            if (showBackground.get()) {
                int bgOp = useGlobalStyle.get() ? SlateClient.get().universalHudBgOpacity : bgColor.getOpacity();
                int bgA = Math.max(0, Math.min(255, Math.round((bgOp / 100.0F) * 255.0F)));
                int bgRgb = useGlobalStyle.get() ? SlateClient.get().universalHudBgRgb : bgColor.resolveRgb(0.0F);
                SlateGlState.drawRoundedRect(lx - 3, curY - 1, lw + 6, 10, 2, (bgA << 24) | bgRgb);
            }
            SlateHudRenderer.drawGradientText(tr, line, lx, curY, palette, spd, i * 0.08F, textShadow.get());
            curY += 10;
        }

        return new int[]{totalW, Math.max(14, curY + 2)};
    }

    private int[] buildPalette() {
        int mode = gradientStops.getIndex();
        if (mode == 0) {
            return new int[]{color1.resolveRgb(0.0F), color2.resolveRgb(0.0F)};
        } else if (mode == 1) {
            return new int[]{color1.resolveRgb(0.0F), color2.resolveRgb(0.0F), color3.resolveRgb(0.0F)};
        }
        return new int[]{color1.resolveRgb(0.0F), color2.resolveRgb(0.0F), color3.resolveRgb(0.0F), color4.resolveRgb(0.0F)};
    }
}
