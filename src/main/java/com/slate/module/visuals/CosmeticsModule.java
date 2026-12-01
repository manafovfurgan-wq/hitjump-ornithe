package com.slate.module.visuals;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlateGlState;
import com.slate.render.SlateWorldUtil;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

public class CosmeticsModule extends Module {
    // --- Vanilla Capes ---
    public final Setting.ModeSetting capeStyle = register(new Setting.ModeSetting(
            "cape", "Vanilla Cape", "Select a client-side 3D cape rendered on your back in F5.",
            "Visual", 0, "Off", "Minecon 2011", "Minecon 2012", "Minecon 2013", "Minecon 2015", "Minecon 2016", "Migrator", "Custom Color"
    ));
    public final Setting.ColorSetting capeCustomColor = register(new Setting.ColorSetting(
            "cape_color", "Custom Cape Color", "Color, opacity, and chroma used when Vanilla Cape is set to Custom Color.",
            "Visual", 0x2DD4BF, 95, false
    ));

    // --- Player Aura ---
    public final Setting.ModeSetting auraStyle = register(new Setting.ModeSetting(
            "aura", "Player Aura", "Cosmetic 3D aura around your player (F5 or 1st-person).",
            "Animation", 0, "Off", "Halo Ring", "Double Helix", "Orbiting Stars", "Ground Pulse"
    ));
    public final Setting.ColorSetting auraColor = register(new Setting.ColorSetting(
            "aura_color", "Aura Color", "Color, opacity, and chroma for your cosmetic player aura.",
            "Animation", 0x38BDF8, 85, true
    ));
    public final Setting.NumberSetting auraSpeed = register(new Setting.NumberSetting(
            "aura_speed", "Aura Speed", "Animation speed of your cosmetic player aura.",
            "Animation", 0.3D, 3.0D, 1.1D, 0.1D, "x"
    ));

    // --- Companion Pets ---
    public final Setting.ModeSetting petType = register(new Setting.ModeSetting(
            "pet", "Companion Pet", "Client-side animated companion floating beside you.",
            "Visual", 0, "Off", "Baby Bunny", "Floating Cube", "Mini Ghost", "Dragon Orb"
    ));
    public final Setting.ColorSetting petColor = register(new Setting.ColorSetting(
            "pet_color", "Pet Color", "Primary color, opacity, and chroma for your companion pet.",
            "Visual", 0x1E222D, 98, false
    ));
    public final Setting.NumberSetting petScale = register(new Setting.NumberSetting(
            "pet_scale", "Pet Scale", "Size multiplier of your companion pet.",
            "Visual", 0.5D, 1.6D, 0.9D, 0.05D, "x"
    ));
    public final Setting.BoolSetting showInFirstPerson = register(new Setting.BoolSetting(
            "first_person", "Show in 1st Person", "Turn OFF to only show cape/aura/pets in F5 so PvP view stays clean.",
            "Render", false
    ));
    public final Setting.BoolSetting preview = addPreviewSetting(
            "Forces Cosmetics visible even in 1st-person while tuning styles & colors."
    );

    private boolean perspSearched = false;
    private Field optsField = null;
    private Field perspField = null;

    private boolean yawSearched = false;
    private Field bodyYawField = null;

    public CosmeticsModule() {
        super(
                "cosmetics",
                "Cosmetics",
                Category.VISUALS,
                "Client-side Vanilla Capes, Player Auras, and customizable Companion Pets.",
                "ON: Renders pure client-side cosmetics with zero server packets:\n" +
                "- Vanilla Capes: Physics-swaying 3D cape styled after Minecon 2011-2016, Migrator, or Custom Chroma.\n" +
                "- Player Aura: Halo Ring, Double Helix, Orbiting Stars, or Ground Pulse.\n" +
                "- Companion Pets: Customizable Baby Bunny, Floating Cube, Mini Ghost, or Dragon Orb.\n" +
                "Hides automatically in 1st-person by default so your PvP vision is never cluttered."
        );
    }

    @Override
    public void onRender3D(Minecraft client, float tickDelta, double camX, double camY, double camZ) {
        if (!isEnabled() && !preview.get()) return;
        if (client == null || client.player == null) return;

        int persp = getPerspective(client);
        if (persp == 0 && !showInFirstPerson.get() && !preview.get()) return;

        double[] b = SlateWorldUtil.getEntityBounds(client.player, tickDelta);
        if (b == null) return;

        double px = b[6] - camX;
        double py = b[1] - camY;
        double pz = b[8] - camZ;
        double height = b[10];
        double nowSec = (System.currentTimeMillis() % 120000L) / 1000.0D;

        // 1. Vanilla 3D Cape
        if (capeStyle.getIndex() > 0) {
            renderCape(client.player, px, py, pz, height, nowSec);
        }

        // 2. Player Aura
        if (auraStyle.getIndex() > 0) {
            renderAura(px, py, pz, height, nowSec * auraSpeed.get());
        }

        // 3. Companion Pet
        if (petType.getIndex() > 0) {
            renderPet(px, py, pz, height, nowSec);
        }
    }

    private void renderCape(Object player, double px, double py, double pz, double height, double nowSec) {
        float yawDeg = getBodyYaw(player);
        double[] mot = SlateWorldUtil.getEntityMotion(player);
        double horizSpeed = Math.sqrt(mot[0] * mot[0] + mot[2] * mot[2]);
        float tilt = (float) Math.min(58.0D, 8.0D + horizSpeed * 185.0D + Math.sin(nowSec * 3.0D) * 2.5D);

        int[] palette = resolveCapePalette(capeStyle.getIndex());
        int primaryArgb = palette[0];
        int emblemArgb = palette[1];

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_COLOR_BUFFER_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_DEPTH_TEST);

            GL11.glTranslated(px, py + height * 0.78D, pz);
            GL11.glRotatef(180.0F - yawDeg, 0.0F, 1.0F, 0.0F);
            GL11.glTranslated(0.0D, 0.0D, 0.145D);
            GL11.glRotatef(tilt, 1.0F, 0.0F, 0.0F);

            double cw = 0.31D;
            double ch = 0.96D;
            double ct = 0.025D;

            // Main cape slab
            SlateWorldUtil.drawBoxFilled3D(-cw, -ch, 0.0D, cw, 0.0D, ct, primaryArgb, false);
            // Emblem stripe / icon center
            SlateWorldUtil.drawBoxFilled3D(-cw * 0.42D, -ch * 0.72D, -0.004D, cw * 0.42D, -ch * 0.24D, ct + 0.004D, emblemArgb, false);
            // Clean dark trim outline
            SlateWorldUtil.drawBoxWireframe3D(-cw, -ch, 0.0D, cw, 0.0D, ct, 1.2F, 0xAA0B0E14, false);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private int[] resolveCapePalette(int style) {
        switch (style) {
            case 1: return new int[]{0xF2B91C1C, 0xFF111827}; // Minecon 2011 Red + Creeper Black
            case 2: return new int[]{0xF21E3A8A, 0xFFFACC15}; // Minecon 2012 Royal Blue + Gold Pick
            case 3: return new int[]{0xF2047857, 0xFF94A3B8}; // Minecon 2013 Emerald + Piston Gray
            case 4: return new int[]{0xF21F2937, 0xFF38BDF8}; // Minecon 2015 Iron Golem Dark + Cyan
            case 5: return new int[]{0xF218181B, 0xFFD946EF}; // Minecon 2016 Enderman Black + Magenta
            case 6: return new int[]{0xF2DC2626, 0xFFF59E0B}; // Migrator Red + Gold Trim
            default: {
                int argb = capeCustomColor.resolveArgb(0.0F);
                return new int[]{argb, 0xEEFFFFFF};
            }
        }
    }

    private void renderAura(double px, double py, double pz, double h, double t) {
        int style = auraStyle.getIndex();
        int argb = auraColor.resolveArgb(0.0F);
        int alpha = (argb >>> 24) & 0xFF;
        if (alpha <= 2) return;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LINE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_LINE_SMOOTH);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glLineWidth(2.2F);

            if (style == 1) {
                // Halo Ring
                drawCircle3D(px, py + h + 0.25D + Math.sin(t * 2.5D) * 0.05D, pz, 0.36D, 32, auraColor, 0.0F);
            } else if (style == 2) {
                // Double Helix
                for (int s = 0; s < 2; s++) {
                    double offset = s * Math.PI;
                    GL11.glBegin(GL11.GL_LINE_STRIP);
                    for (int i = 0; i <= 28; i++) {
                        float f = i / 28.0F;
                        SlateGlState.setColor(auraColor.resolveArgb(f));
                        double a = t * 2.4D + offset + f * Math.PI * 3.5D;
                        GL11.glVertex3d(px + Math.cos(a) * 0.62D, py + f * h, pz + Math.sin(a) * 0.62D);
                    }
                    GL11.glEnd();
                }
            } else if (style == 3) {
                // Orbiting Stars (4 glowing cubes)
                for (int k = 0; k < 4; k++) {
                    double ang = t * 2.2D + k * (Math.PI * 0.5D);
                    double ox = px + Math.cos(ang) * 0.72D;
                    double oz = pz + Math.sin(ang) * 0.72D;
                    double oy = py + h * 0.55D + Math.sin(t * 3.0D + k) * 0.28D;
                    int c = auraColor.resolveArgb(k * 0.25F);
                    SlateWorldUtil.drawBoxFilled3D(ox - 0.06D, oy - 0.06D, oz - 0.06D, ox + 0.06D, oy + 0.06D, oz + 0.06D, c, false);
                }
            } else if (style == 4) {
                // Ground Pulse
                for (int w = 0; w < 2; w++) {
                    double frac = (t * 0.75D + w * 0.5D) % 1.0D;
                    double rad = 0.38D + frac * 0.78D;
                    int raw = auraColor.resolveArgb((float) w * 0.4F);
                    int a = Math.round(((raw >>> 24) & 0xFF) * (1.0F - (float) frac));
                    SlateGlState.setColor((a << 24) | (raw & 0xFFFFFF));
                    GL11.glBegin(GL11.GL_LINE_LOOP);
                    for (int i = 0; i < 32; i++) {
                        double ang = (Math.PI * 2.0D * i) / 32.0D;
                        GL11.glVertex3d(px + Math.cos(ang) * rad, py + 0.04D, pz + Math.sin(ang) * rad);
                    }
                    GL11.glEnd();
                }
            }
        } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopAttrib();
        }
    }

    private void drawCircle3D(double cx, double y, double cz, double r, int segs, Setting.ColorSetting col, float shift) {
        GL11.glBegin(GL11.GL_LINE_LOOP);
        for (int i = 0; i < segs; i++) {
            float f = i / (float) segs;
            SlateGlState.setColor(col.resolveArgb(f + shift));
            double ang = (Math.PI * 2.0D * i) / segs;
            GL11.glVertex3d(cx + Math.cos(ang) * r, y, cz + Math.sin(ang) * r);
        }
        GL11.glEnd();
    }

    private void renderPet(double px, double py, double pz, double h, double nowSec) {
        int type = petType.getIndex();
        double sc = petScale.get() * 0.24D;
        double orbitAng = nowSec * 1.15D;
        double bx = px + Math.cos(orbitAng) * 0.85D;
        double bz = pz + Math.sin(orbitAng) * 0.85D;
        double by = py + h * 0.72D + Math.sin(nowSec * 3.2D) * 0.14D;

        int bodyArgb = petColor.resolveArgb(0.0F);
        int accentArgb = 0xEEFFFFFF;

        if (type == 1) {
            // Baby Bunny (body + head + 2 ears)
            SlateWorldUtil.drawBoxFilled3D(bx - sc, by - sc * 0.6D, bz - sc * 1.1D, bx + sc, by + sc * 0.6D, bz + sc * 1.1D, bodyArgb, false);
            SlateWorldUtil.drawBoxFilled3D(bx - sc * 0.7D, by + sc * 0.45D, bz + sc * 0.35D, bx + sc * 0.7D, by + sc * 1.45D, bz + sc * 1.45D, bodyArgb, false);
            SlateWorldUtil.drawBoxFilled3D(bx - sc * 0.55D, by + sc * 1.45D, bz + sc * 0.55D, bx - sc * 0.15D, by + sc * 2.45D, bz + sc * 0.95D, bodyArgb, false);
            SlateWorldUtil.drawBoxFilled3D(bx + sc * 0.15D, by + sc * 1.45D, bz + sc * 0.55D, bx + sc * 0.55D, by + sc * 2.45D, bz + sc * 0.95D, bodyArgb, false);
            SlateWorldUtil.drawBoxWireframe3D(bx - sc, by - sc * 0.6D, bz - sc * 1.1D, bx + sc, by + sc * 0.6D, bz + sc * 1.1D, 1.1F, accentArgb, false);
        } else if (type == 2) {
            // Floating Cube with inner glow core
            SlateWorldUtil.drawBoxGlow3D(bx - sc, by - sc, bz - sc, bx + sc, by + sc, bz + sc, bodyArgb & 0xFFFFFF, 2, 55, false);
            SlateWorldUtil.drawBoxFilled3D(bx - sc, by - sc, bz - sc, bx + sc, by + sc, bz + sc, bodyArgb, false);
            SlateWorldUtil.drawBoxWireframe3D(bx - sc, by - sc, bz - sc, bx + sc, by + sc, bz + sc, 1.5F, accentArgb, false);
        } else if (type == 3) {
            // Mini Ghost (translucent tall cube + glowing eyes)
            int ghostArgb = (Math.min(180, (bodyArgb >>> 24) & 0xFF) << 24) | (bodyArgb & 0xFFFFFF);
            SlateWorldUtil.drawBoxFilled3D(bx - sc * 0.75D, by - sc * 1.1D, bz - sc * 0.75D, bx + sc * 0.75D, by + sc * 1.0D, bz + sc * 0.75D, ghostArgb, false);
            SlateWorldUtil.drawBoxGlow3D(bx - sc * 0.75D, by - sc * 1.1D, bz - sc * 0.75D, bx + sc * 0.75D, by + sc * 1.0D, bz + sc * 0.75D, 0x38BDF8, 2, 45, false);
        } else {
            // Dragon Orb (bright glowing core + outer ring)
            SlateWorldUtil.drawBoxGlow3D(bx - sc * 0.8D, by - sc * 0.8D, bz - sc * 0.8D, bx + sc * 0.8D, by + sc * 0.8D, bz + sc * 0.8D, bodyArgb & 0xFFFFFF, 3, 70, false);
            SlateWorldUtil.drawBoxFilled3D(bx - sc * 0.6D, by - sc * 0.6D, bz - sc * 0.6D, bx + sc * 0.6D, by + sc * 0.6D, bz + sc * 0.6D, bodyArgb, false);
            SlateWorldUtil.drawBoxWireframe3D(bx - sc, by - sc, bz - sc, bx + sc, by + sc, bz + sc, 1.4F, 0xFFD946EF, false);
        }
    }

    private int getPerspective(Minecraft mc) {
        if (!perspSearched && mc != null) {
            perspSearched = true;
            try {
                for (Field f : mc.getClass().getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                    String tn = f.getType().getName().toLowerCase();
                    if (tn.contains("option") || tn.contains("setting")) {
                        f.setAccessible(true);
                        Object opts = f.get(mc);
                        if (opts == null) continue;
                        for (Field of : opts.getClass().getDeclaredFields()) {
                            if (!Modifier.isStatic(of.getModifiers()) && of.getType() == int.class) {
                                String fn = of.getName().toLowerCase();
                                if (fn.contains("perspective") || fn.contains("thirdperson")) {
                                    of.setAccessible(true);
                                    optsField = f;
                                    perspField = of;
                                    break;
                                }
                            }
                        }
                        if (perspField != null) break;
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (optsField != null && perspField != null) {
            try {
                Object opts = optsField.get(mc);
                if (opts != null) return perspField.getInt(opts);
            } catch (Throwable ignored) {}
        }
        return 1;
    }

    private float getBodyYaw(Object player) {
        if (!yawSearched && player != null) {
            yawSearched = true;
            Class<?> c = player.getClass();
            while (c != null && c != Object.class && !c.getName().startsWith("java.")) {
                for (Field f : c.getDeclaredFields()) {
                    if (!Modifier.isStatic(f.getModifiers()) && f.getType() == float.class) {
                        String n = f.getName().toLowerCase();
                        if (n.equals("yaw") || n.equals("rotationyaw") || n.contains("bodyyaw")) {
                            f.setAccessible(true);
                            bodyYawField = f;
                            break;
                        }
                    }
                }
                if (bodyYawField != null) break;
                c = c.getSuperclass();
            }
        }
        if (bodyYawField != null) {
            try { return bodyYawField.getFloat(player); } catch (Throwable ignored) {}
        }
        return 0.0F;
    }
}
