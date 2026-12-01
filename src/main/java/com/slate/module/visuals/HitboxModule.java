package com.slate.module.visuals;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlateGlState;
import com.slate.render.SlateWorldUtil;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;

import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

public class HitboxModule extends Module {
    // --- 3D Hitbox Settings ---
    public final Setting.BoolSetting wireframeEnabled = register(new Setting.BoolSetting(
            "wireframe", "3D Hitbox Wireframe", "Render the 3D bounding wireframe around entities.",
            "Visual", true
    ));
    public final Setting.ColorSetting hitboxColor = register(new Setting.ColorSetting(
            "hitbox_color", "Hitbox Color", "Color, opacity, and chroma for 3D hitboxes.",
            "Visual", 0xFFFFFF, 85, false
    ));
    public final Setting.NumberSetting hitboxThickness = register(new Setting.NumberSetting(
            "hitbox_thickness", "Hitbox Line Width", "Line width (thickness) of the 3D hitbox wireframe.",
            "Visual", 1.0D, 6.0D, 1.8D, 0.2D, "px"
    ));
    public final Setting.BoolSetting hitboxGlow = register(new Setting.BoolSetting(
            "hitbox_glow", "Hitbox Glow", "Adds a soft additive glow shell around hitboxes.",
            "Visual", false
    ));
    public final Setting.NumberSetting hitboxGlowOpacity = register(new Setting.NumberSetting(
            "hitbox_glow_op", "Hitbox Glow Opacity", "Opacity of the 3D hitbox glow shell.",
            "Visual", 5.0D, 100.0D, 45.0D, 5.0D, "%"
    ));
    public final Setting.BoolSetting hitboxThroughWalls = register(new Setting.BoolSetting(
            "hitbox_walls", "Hitbox Through Walls", "Allow 3D hitboxes to show through blocks.",
            "Render", false
    ));
    public final Setting.NumberSetting hitboxRange = register(new Setting.NumberSetting(
            "hitbox_range", "Hitbox Render Range", "Maximum render distance for 3D hitboxes.",
            "Render", 4.0D, 128.0D, 48.0D, 2.0D, "m"
    ));
    public final Setting.BoolSetting eyeLevelLine = register(new Setting.BoolSetting(
            "eye_line", "Eye-Level Line", "Draws a thin red ring at each entity's eye height.",
            "Visual", true
    ));
    public final Setting.ModeSetting entityFilter = register(new Setting.ModeSetting(
            "filter", "Entity Filter", "Which entities receive 3D hitboxes and the sweeping square.",
            "Render", 0, "Players Only", "All Entities"
    ));

    // --- Separate Sweeping Square Animation Settings ---
    public final Setting.BoolSetting squareEnabled = register(new Setting.BoolSetting(
            "square_on", "Sweeping Square", "Independent toggle for the clean square sweeping up and down the hitbox.",
            "Animation", true
    ));
    public final Setting.ColorSetting squareColor = register(new Setting.ColorSetting(
            "square_color", "Square Color", "Independent color, opacity, and chroma for the sweeping square.",
            "Animation", 0x2DD4BF, 95, true
    ));
    public final Setting.NumberSetting squareThickness = register(new Setting.NumberSetting(
            "square_width", "Square Line Width", "Stroke thickness of the sweeping square.",
            "Animation", 1.0D, 6.0D, 2.4D, 0.2D, "px"
    ));
    public final Setting.NumberSetting squareSpeed = register(new Setting.NumberSetting(
            "square_speed", "Square Sweep Speed", "Up-and-down oscillation speed of the square.",
            "Animation", 0.25D, 3.0D, 1.15D, 0.05D, "x"
    ));
    public final Setting.NumberSetting squareRange = register(new Setting.NumberSetting(
            "square_range", "Square Render Range", "Independent render distance for the sweeping square animation.",
            "Animation", 4.0D, 128.0D, 32.0D, 2.0D, "m"
    ));
    public final Setting.BoolSetting squareThroughWalls = register(new Setting.BoolSetting(
            "square_walls", "Square Through Walls", "Turn OFF to prevent the sweeping square from showing through walls.",
            "Animation", false
    ));
    public final Setting.BoolSetting squareGlow = register(new Setting.BoolSetting(
            "square_glow", "Square Glow", "Adds a soft glow band around the sweeping square.",
            "Animation", true
    ));
    public final Setting.NumberSetting squareGlowOpacity = register(new Setting.NumberSetting(
            "square_glow_op", "Square Glow Opacity", "Intensity of the sweeping square glow.",
            "Animation", 5.0D, 100.0D, 55.0D, 5.0D, "%"
    ));
    public final Setting.BoolSetting proximityEaseIn = register(new Setting.BoolSetting(
            "ease_in", "Proximity Ease-In", "Smoothly fades & scales the sweeping square in when an entity enters range.",
            "Animation", true
    ));
    public final Setting.NumberSetting easeInMs = register(new Setting.NumberSetting(
            "ease_ms", "Ease-In Duration", "How long the proximity ease-in animation takes.",
            "Animation", 80.0D, 1000.0D, 280.0D, 20.0D, "ms"
    ));
    public final Setting.BoolSetting previewOnSelf = addPreviewSetting(
            "Renders the 3D hitbox and sweeping square on yourself in F5 third-person view."
    );

    // Properly pruned per-frame so re-entering range ALWAYS replays proximity ease-in!
    private final Map<Object, Long> enteredRangeMs = new WeakHashMap<Object, Long>();
    private final Set<Object> currentlyInSquareRange = new HashSet<Object>();

    public HitboxModule() {
        super(
                "hitboxes_3d",
                "Hitboxes & Square",
                Category.VISUALS,
                "3D entity hitboxes with a separate customizable up-and-down sweeping square.",
                "ON: Renders crisp 3D entity hitboxes (custom line width, color, opacity, chroma, glow, range, through-walls) and an independently controlled sweeping square that glides smoothly up and down the hitbox.\n" +
                "Proximity Ease-In resets cleanly the moment an entity leaves Square Render Range, so re-approaching always plays the smooth ease-in transition."
        );
    }

    @Override
    public void onRender3D(Minecraft client, float tickDelta, double camX, double camY, double camZ) {
        if (!isEnabled() && !previewOnSelf.get()) return;
        if (client == null || client.player == null) return;

        List<?> targets = (entityFilter.getIndex() == 0)
                ? SlateWorldUtil.getLoadedPlayers(client)
                : SlateWorldUtil.getLoadedEntities(client);

        long now = System.currentTimeMillis();
        currentlyInSquareRange.clear();

        double hbMaxR = hitboxRange.get();
        double sqMaxR = squareRange.get();

        for (int i = 0; i < targets.size(); i++) {
            Object ent = targets.get(i);
            if (ent == null || SlateWorldUtil.isEntityDead(ent)) continue;

            boolean isSelf = (ent == client.player);
            if (isSelf && !previewOnSelf.get()) continue;
            if (!isSelf && !isEnabled()) continue;
            if (!isSelf && SlateWorldUtil.isEntityInvisible(ent)) continue;

            double[] b = SlateWorldUtil.getEntityBounds(ent, tickDelta);
            if (b == null) continue;

            double dist = isSelf ? 0.0D : SlateWorldUtil.distanceToCam(b[6], b[7], b[8]);
            double x0 = b[0] - camX, y0 = b[1] - camY, z0 = b[2] - camZ;
            double x1 = b[3] - camX, y1 = b[4] - camY, z1 = b[5] - camZ;

            // 1. 3D Hitbox Wireframe & Glow
            if (wireframeEnabled.get() && dist <= hbMaxR) {
                int argb = hitboxColor.resolveArgb(0.0F);
                if (hitboxGlow.get()) {
                    SlateWorldUtil.drawBoxGlow3D(x0, y0, z0, x1, y1, z1, argb & 0xFFFFFF,
                            2, hitboxGlowOpacity.getInt(), hitboxThroughWalls.get());
                }
                SlateWorldUtil.drawBoxWireframe3D(x0, y0, z0, x1, y1, z1,
                        hitboxThickness.getFloat(), argb, hitboxThroughWalls.get());

                if (eyeLevelLine.get()) {
                    double eyeY = y0 + (y1 - y0) * 0.85D;
                    drawHorizontalSquare(x0 - 0.01D, eyeY, z0 - 0.01D, x1 + 0.01D, z1 + 0.01D,
                            1.4F, 0xCCFF3B3B, hitboxThroughWalls.get());
                }
            }

            // 2. Separate Sweeping Square Animation
            if (squareEnabled.get() && dist <= sqMaxR) {
                currentlyInSquareRange.add(ent);
                float ease = 1.0F;
                if (proximityEaseIn.get() && !isSelf) {
                    Long seen = enteredRangeMs.get(ent);
                    if (seen == null) {
                        seen = Long.valueOf(now);
                        enteredRangeMs.put(ent, seen);
                    }
                    float t = (now - seen.longValue()) / Math.max(1.0F, easeInMs.getFloat());
                    if (t < 1.0F) {
                        float c = Math.max(0.0F, t);
                        ease = 1.0F - (1.0F - c) * (1.0F - c) * (1.0F - c);
                    }
                }

                double speed = squareSpeed.get();
                double phase = ((now % 60000L) / 1000.0D) * speed * 2.4D;
                double frac = Math.sin(phase) * 0.5D + 0.5D;
                double sqY = y0 + frac * (y1 - y0);

                double pad = 0.03D + (1.0D - ease) * 0.14D;
                int rawArgb = squareColor.resolveArgb((float) frac * 0.25F);
                int a = Math.round(((rawArgb >>> 24) & 0xFF) * ease);
                int finalArgb = (a << 24) | (rawArgb & 0xFFFFFF);

                if (squareGlow.get()) {
                    SlateWorldUtil.drawBoxGlow3D(
                            x0 - pad, sqY - 0.035D, z0 - pad,
                            x1 + pad, sqY + 0.035D, z1 + pad,
                            finalArgb & 0xFFFFFF, 2,
                            Math.round(squareGlowOpacity.getFloat() * ease),
                            squareThroughWalls.get()
                    );
                }
                drawHorizontalSquare(x0 - pad, sqY, z0 - pad, x1 + pad, z1 + pad,
                        squareThickness.getFloat(), finalArgb, squareThroughWalls.get());
            }
        }

        // Evict entities that left Square Render Range so proximity ease-in triggers cleanly next time!
        Iterator<Object> it = enteredRangeMs.keySet().iterator();
        while (it.hasNext()) {
            if (!currentlyInSquareRange.contains(it.next())) {
                it.remove();
            }
        }
    }

    private static void drawHorizontalSquare(
            double x0, double y, double z0, double x1, double z1,
            float width, int argb, boolean throughWalls
    ) {
        if (((argb >>> 24) & 0xFF) <= 2) return;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LINE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_LINE_SMOOTH);
            if (throughWalls) {
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL11.glDepthMask(false);
            } else {
                GL11.glEnable(GL11.GL_DEPTH_TEST);
            }
            GL11.glLineWidth(Math.max(1.0F, width));
            SlateGlState.setColor(argb);
            GL11.glBegin(GL11.GL_LINE_LOOP);
            GL11.glVertex3d(x0, y, z0);
            GL11.glVertex3d(x1, y, z0);
            GL11.glVertex3d(x1, y, z1);
            GL11.glVertex3d(x0, y, z1);
            GL11.glEnd();
        } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopAttrib();
        }
    }
}
