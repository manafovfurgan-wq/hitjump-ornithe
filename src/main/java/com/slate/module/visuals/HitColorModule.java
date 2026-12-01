package com.slate.module.visuals;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.render.SlateWorldUtil;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public class HitColorModule extends Module {
    public final Setting.ColorSetting hitColor = register(new Setting.ColorSetting(
            "color", "Hit Flash Color", "Color, opacity, and chroma for the damage overlay.",
            "Visual", 0xFF4757, 36, false
    ));
    public final Setting.BoolSetting outline = register(new Setting.BoolSetting(
            "outline", "Hit Outline", "Also flashes a crisp wireframe outline when a player is hit.",
            "Visual", true
    ));
    public final Setting.NumberSetting outlineWidth = register(new Setting.NumberSetting(
            "width", "Outline Width", "Line width of the hit outline.",
            "Visual", 1.0D, 5.0D, 2.0D, 0.2D, "px"
    ));
    public final Setting.BoolSetting glow = register(new Setting.BoolSetting(
            "glow", "Hit Glow", "Soft additive glow burst on hit.",
            "Visual", true
    ));
    public final Setting.NumberSetting flashDuration = register(new Setting.NumberSetting(
            "duration", "Flash Duration", "How long the custom hit color fades out after damage.",
            "Animation", 150.0D, 900.0D, 450.0D, 25.0D, "ms"
    ));
    public final Setting.BoolSetting throughBlocks = register(new Setting.BoolSetting(
            "through_blocks", "Through Blocks", "Allows the custom hit flash to remain visible through blocks.",
            "Render", false
    ));
    public final Setting.NumberSetting renderRange = register(new Setting.NumberSetting(
            "range", "Render Range", "Maximum distance to show custom hit colors.",
            "Render", 8.0D, 128.0D, 64.0D, 4.0D, "m"
    ));
    public final Setting.BoolSetting preview = addPreviewSetting(
            "Pulses the custom hit color on yourself in F5 third-person view so you can tune opacity & glow."
    );

    private final Map<Object, Float> lastHealthMap = new WeakHashMap<Object, Float>();
    private final Map<Object, Long> lastHitMsMap = new WeakHashMap<Object, Long>();

    public HitColorModule() {
        super(
                "hit_color",
                "Custom Hit Color",
                Category.VISUALS,
                "Customizable entity damage flash with fade-out, glow, and Through-Blocks support.",
                "ON: Detects damage ticks on players and renders a smooth fading custom-colored damage overlay, optional wireframe outline, and optional glow shell.\n" +
                "Attributes: Color/Opacity/Chroma, Flash Duration, Outline & Width, Glow, Through-Blocks toggle, Render Range, and Live Preview."
        );
    }

    @Override
    public void onClientTick(Minecraft client) {
        if (!isEnabled() || client == null || client.player == null) return;
        List<?> players = SlateWorldUtil.getLoadedPlayers(client);
        long now = System.currentTimeMillis();
        for (int i = 0; i < players.size(); i++) {
            Object p = players.get(i);
            if (p == null || p == client.player) continue;
            float hp = SlateWorldUtil.getEntityHealth(p);
            if (hp < 0.0F) continue;
            Float prev = lastHealthMap.get(p);
            if (prev != null && hp < prev.floatValue() - 0.05F) {
                lastHitMsMap.put(p, Long.valueOf(now));
            }
            lastHealthMap.put(p, Float.valueOf(hp));
        }
    }

    @Override
    public void onRender3D(Minecraft client, float tickDelta, double camX, double camY, double camZ) {
        if (!isEnabled() && !preview.get()) return;
        if (client == null || client.player == null) return;

        long now = System.currentTimeMillis();
        float dur = Math.max(100.0F, flashDuration.getFloat());
        double maxR = renderRange.get();
        int rawArgb = hitColor.resolveArgb(0.0F);
        int baseAlpha = (rawArgb >>> 24) & 0xFF;
        int rgb = rawArgb & 0xFFFFFF;
        boolean xray = throughBlocks.get();

        if (preview.get()) {
            double[] sb = SlateWorldUtil.getEntityBounds(client.player, tickDelta);
            if (sb != null) {
                float pulse = (float) (Math.sin((now % 1600L) / 1600.0D * Math.PI));
                renderHitOverlay(sb, camX, camY, camZ, rgb, Math.round(baseAlpha * pulse), pulse, xray);
            }
        }

        if (!isEnabled()) return;
        List<?> players = SlateWorldUtil.getLoadedPlayers(client);
        for (int i = 0; i < players.size(); i++) {
            Object p = players.get(i);
            if (p == null || p == client.player || SlateWorldUtil.isEntityDead(p)) continue;
            Long hitMs = lastHitMsMap.get(p);
            if (hitMs == null) continue;

            float elapsed = now - hitMs.longValue();
            if (elapsed > dur) continue;

            double[] b = SlateWorldUtil.getEntityBounds(p, tickDelta);
            if (b == null) continue;
            if (SlateWorldUtil.distanceToCam(b[6], b[7], b[8]) > maxR) continue;

            float fade = 1.0F - (elapsed / dur);
            int alpha = Math.round(baseAlpha * fade);
            renderHitOverlay(b, camX, camY, camZ, rgb, alpha, fade, xray);
        }
    }

    private void renderHitOverlay(double[] b, double camX, double camY, double camZ,
                                  int rgb, int fillAlpha, float fade, boolean xray) {
        double pad = 0.015D;
        double x0 = b[0] - camX - pad, y0 = b[1] - camY - pad, z0 = b[2] - camZ - pad;
        double x1 = b[3] - camX + pad, y1 = b[4] - camY + pad, z1 = b[5] - camZ + pad;

        if (glow.get()) {
            SlateWorldUtil.drawBoxGlow3D(x0, y0, z0, x1, y1, z1, rgb, 2, Math.round(55.0F * fade), xray);
        }
        if (fillAlpha > 2) {
            SlateWorldUtil.drawBoxFilled3D(x0, y0, z0, x1, y1, z1, (fillAlpha << 24) | rgb, xray);
        }
        if (outline.get()) {
            int outA = Math.min(255, Math.round(215.0F * fade));
            SlateWorldUtil.drawBoxWireframe3D(x0, y0, z0, x1, y1, z1, outlineWidth.getFloat(), (outA << 24) | rgb, xray);
        }
    }
}
