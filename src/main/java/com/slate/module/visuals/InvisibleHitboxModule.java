package com.slate.module.visuals;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.render.SlateWorldUtil;
import net.minecraft.client.Minecraft;

import java.util.List;

public class InvisibleHitboxModule extends Module {
    public final Setting.ColorSetting color = register(new Setting.ColorSetting(
            "color", "Invis Hitbox Color", "Color, opacity, and chroma for invisible entity hitboxes.",
            "Visual", 0xF472B6, 90, false
    ));
    public final Setting.NumberSetting thickness = register(new Setting.NumberSetting(
            "thickness", "Line Width", "Stroke thickness of invisible entity hitboxes.",
            "Visual", 1.0D, 6.0D, 2.2D, 0.2D, "px"
    ));
    public final Setting.BoolSetting fill = register(new Setting.BoolSetting(
            "fill", "Box Fill", "Adds a subtle translucent fill inside invisible entity hitboxes.",
            "Visual", true
    ));
    public final Setting.NumberSetting fillOpacity = register(new Setting.NumberSetting(
            "fill_opacity", "Fill Opacity", "Opacity of the inner fill box.",
            "Visual", 5.0D, 80.0D, 16.0D, 1.0D, "%"
    ));
    public final Setting.BoolSetting glow = register(new Setting.BoolSetting(
            "glow", "Glow Effect", "Soft glow shell around invisible entity hitboxes.",
            "Visual", true
    ));
    public final Setting.NumberSetting glowOpacity = register(new Setting.NumberSetting(
            "glow_op", "Glow Opacity", "Opacity of the glow effect.",
            "Visual", 5.0D, 100.0D, 45.0D, 5.0D, "%"
    ));
    public final Setting.NumberSetting renderRange = register(new Setting.NumberSetting(
            "range", "Render Range", "Maximum distance to highlight invisible entities.",
            "Render", 4.0D, 128.0D, 56.0D, 2.0D, "m"
    ));
    public final Setting.BoolSetting throughWalls = register(new Setting.BoolSetting(
            "through_walls", "Through Walls", "Show invisible entity hitboxes through blocks.",
            "Render", false
    ));
    public final Setting.BoolSetting playersOnly = register(new Setting.BoolSetting(
            "players_only", "Players Only", "Only highlight invisible players (ignores armor stands/mobs).",
            "Render", true
    ));
    public final Setting.BoolSetting preview = addPreviewSetting(
            "Shows the invisible hitbox style on yourself in F5 third-person view."
    );

    public InvisibleHitboxModule() {
        super(
                "invis_hitbox",
                "Invisible Hitbox",
                Category.VISUALS,
                "Highlights invisible players/entities with full visual and distance customization.",
                "ON: Detects invisible entities via the 1.8.9 DataTracker visibility flag and renders a customizable 3D hitbox wireframe, optional translucent fill, and optional glow shell.\n" +
                "Attributes: Color/Opacity/Chroma, Line Width, Fill & Fill Opacity, Glow & Glow Opacity, Render Range, Through-Walls, Players Only, and Live Preview."
        );
    }

    @Override
    public void onRender3D(Minecraft client, float tickDelta, double camX, double camY, double camZ) {
        if (!isEnabled() && !preview.get()) return;
        if (client == null || client.player == null) return;

        List<?> list = playersOnly.get()
                ? SlateWorldUtil.getLoadedPlayers(client)
                : SlateWorldUtil.getLoadedEntities(client);

        double maxR = renderRange.get();
        int argb = color.resolveArgb(0.0F);
        int alpha = (argb >>> 24) & 0xFF;

        for (int i = 0; i < list.size(); i++) {
            Object ent = list.get(i);
            if (ent == null || SlateWorldUtil.isEntityDead(ent)) continue;

            boolean isSelf = (ent == client.player);
            if (isSelf && !preview.get()) continue;
            if (!isSelf && (!isEnabled() || !SlateWorldUtil.isEntityInvisible(ent))) continue;

            double[] b = SlateWorldUtil.getEntityBounds(ent, tickDelta);
            if (b == null) continue;

            double dist = isSelf ? 0.0D : SlateWorldUtil.distanceToCam(b[6], b[7], b[8]);
            if (dist > maxR) continue;

            double x0 = b[0] - camX, y0 = b[1] - camY, z0 = b[2] - camZ;
            double x1 = b[3] - camX, y1 = b[4] - camY, z1 = b[5] - camZ;

            if (glow.get()) {
                SlateWorldUtil.drawBoxGlow3D(x0, y0, z0, x1, y1, z1, argb & 0xFFFFFF,
                        2, glowOpacity.getInt(), throughWalls.get());
            }
            if (fill.get()) {
                int fillA = Math.round((fillOpacity.getFloat() / 100.0F) * alpha);
                SlateWorldUtil.drawBoxFilled3D(x0, y0, z0, x1, y1, z1, (fillA << 24) | (argb & 0xFFFFFF), throughWalls.get());
            }
            SlateWorldUtil.drawBoxWireframe3D(x0, y0, z0, x1, y1, z1,
                    thickness.getFloat(), argb, throughWalls.get());
        }
    }
}
