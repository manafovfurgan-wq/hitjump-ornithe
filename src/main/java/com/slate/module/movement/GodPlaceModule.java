package com.slate.module.movement;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlateGlState;
import com.slate.core.SlateInput;
import com.slate.core.SlatePlayerUtil;
import com.slate.render.SlateWorldUtil;
import com.slate.ui.SlateGuiHelper;
import net.minecraft.client.Minecraft;

public class GodPlaceModule extends Module {
    public final Setting.ModeSetting mode = register(new Setting.ModeSetting(
            "mode", "Placement Mode", "Regular works with any item; Blocks Only restricts fast placement to blocks; Hold RMB accelerates normal right-click.",
            "General", 1, "Regular", "Blocks Only", "Hold RMB"
    ));
    public final Setting.KeybindSetting holdKey = register(new Setting.KeybindSetting(
            "hold_key", "GodPlace Hold Key", "Key or mouse button to hold for rapid placement (default: Middle Mouse).",
            "General", SlateInput.encodeMouseButton(2) // Middle Mouse Button
    ));
    public final Setting.NumberSetting placementDelay = register(new Setting.NumberSetting(
            "delay", "Placement Delay", "Cooldown cap in ticks between placements (0t = fastest).",
            "General", 0.0D, 4.0D, 0.0D, 1.0D, "t"
    ));
    public final Setting.BoolSetting faceLockHud = register(new Setting.BoolSetting(
            "face_lock", "Face-Lock Indicator", "Shows a clean lock pill under your crosshair when aimed at a placeable block face.",
            "HUD", true
    ));
    public final Setting.ColorSetting indicatorColor = register(new Setting.ColorSetting(
            "ind_color", "Indicator Color", "Color, opacity, and chroma for the Face-Lock HUD indicator.",
            "Visual", 0x2DD4BF, 92, false
    ));
    public final Setting.NumberSetting indicatorOffsetY = register(new Setting.NumberSetting(
            "ind_y", "Indicator Offset Y", "Vertical distance below the crosshair for the Face-Lock pill.",
            "HUD", 8.0D, 42.0D, 14.0D, 1.0D, "px"
    ));
    public final Setting.BoolSetting preview = addPreviewSetting(
            "Shows the GodPlace Face-Lock indicator below your crosshair so you can customize color & position."
    );

    private boolean holdingVirtualRmb = false;
    private boolean activeThisTick = false;

    public GodPlaceModule() {
        super(
                "god_place",
                "GodPlace (FastPlace)",
                Category.MOVEMENT,
                "Hold-key fast block placement with customizable tick delay and Face-Lock HUD indicator.",
                "ON: Caps Minecraft's right-click placement timer to your Placement Delay (default 0t) while holding your GodPlace Hold Key (or RMB in Hold RMB mode).\n" +
                "Face-Lock Indicator displays a crisp pill beneath your crosshair showing which block face is locked for placement."
        );
    }

    @Override
    public String getHudSuffix() {
        return placementDelay.getInt() + "t";
    }

    @Override
    public void onClientTick(Minecraft client) {
        activeThisTick = false;
        if (client == null || client.player == null || client.screen != null) {
            releaseVirtualRmb(client);
            return;
        }

        int m = mode.getIndex();
        boolean blocksOk = (m != 1) || SlatePlayerUtil.isHoldingBlock(client.player);
        boolean keyHeld = (m == 2)
                ? SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_USE)
                : SlateInput.isBindDown(holdKey.getKeyCode());

        if (blocksOk && keyHeld) {
            activeThisTick = true;
            SlatePlayerUtil.capItemUseCooldown(client, placementDelay.getInt());
            if (m != 2) {
                SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_USE, true);
                SlatePlayerUtil.queueKeyClick(client, SlatePlayerUtil.DEF_USE);
                holdingVirtualRmb = true;
            }
        } else {
            releaseVirtualRmb(client);
        }
    }

    @Override
    public void onRender2D(Minecraft client, int screenW, int screenH, float tickDelta) {
        boolean showPreview = preview.get();
        if (!showPreview && (!isEnabled() || !faceLockHud.get())) return;
        if (client == null || client.player == null) return;

        int[] hit = SlateWorldUtil.getCrosshairBlockHit(client);
        boolean hasValidFace = (hit != null) && (mode.getIndex() != 1 || SlatePlayerUtil.isHoldingBlock(client.player));
        if (!showPreview && !hasValidFace) return;

        Object tr = SlateGuiHelper.getTextRenderer(client);
        if (tr == null) return;

        String faceName = (hit != null) ? faceLabel(hit[3]) : "SIDE";
        String text = activeThisTick ? ("LOCKED \u00B7 " + faceName) : ("FACE \u00B7 " + faceName);

        int argb = indicatorColor.resolveArgb(0.0F);
        int alpha = (argb >>> 24) & 0xFF;
        int rgb = argb & 0xFFFFFF;

        int tw = SlateGuiHelper.textWidth(tr, text) + 12;
        double x = (screenW - tw) * 0.5D;
        double y = (screenH * 0.5D) + indicatorOffsetY.get();

        int bgAlpha = Math.round(alpha * 0.52F);
        SlateGlState.drawRoundedRect(x, y, tw, 13.0D, 3.5D, (bgAlpha << 24) | 0x0B0E14);
        SlateGlState.drawRoundedOutline(x, y, tw, 13.0D, 3.5D, 1.0F, activeThisTick ? argb : ((Math.round(alpha * 0.65F) << 24) | rgb));
        SlateGuiHelper.drawCenteredText(tr, text, screenW * 0.5F, (float) (y + 2.5D), activeThisTick ? argb : ((alpha << 24) | 0xE2E8F0), true);
    }

    @Override
    public void onDisable() {
        activeThisTick = false;
        releaseVirtualRmb(com.slate.core.SlateRenderBridge.cachedClient);
    }

    private void releaseVirtualRmb(Minecraft client) {
        if (!holdingVirtualRmb) return;
        holdingVirtualRmb = false;
        if (client != null) {
            boolean phys = SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_USE);
            SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_USE, phys);
        }
    }

    private static String faceLabel(int face) {
        switch (face) {
            case 0: return "BOT";
            case 1: return "TOP";
            case 2: return "N";
            case 3: return "S";
            case 4: return "W";
            default: return "E";
        }
    }
}
