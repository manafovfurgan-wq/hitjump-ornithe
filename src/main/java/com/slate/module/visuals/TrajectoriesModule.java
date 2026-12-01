package com.slate.module.visuals;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlateGlState;
import com.slate.render.SlateWorldUtil;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public class TrajectoriesModule extends Module {
    public final Setting.BoolSetting predictTrajectory = register(new Setting.BoolSetting(
            "predict", "Pre-Render Trajectory", "Simulates exact landing arc & impact ring for Bow, Fireball, Pearl, and Snowballs.",
            "Visual", true
    ));
    public final Setting.BoolSetting ghostBowCharge = register(new Setting.BoolSetting(
            "ghost_bow", "Ghost Bow Preview", "Previews full-charge bow landing arc even before drawing the bow.",
            "Visual", true
    ));
    public final Setting.BoolSetting fireballArc = register(new Setting.BoolSetting(
            "fireball_arc", "Fireball Trajectory", "Shows live straight-line fireball path and blast-radius landing ring.",
            "Visual", true
    ));
    public final Setting.BoolSetting flightTrails = register(new Setting.BoolSetting(
            "trails", "Arrow & Fireball Trails", "Draws glowing tapered 3D motion trails behind in-flight arrows and fireballs.",
            "Visual", true
    ));
    public final Setting.NumberSetting trailLength = register(new Setting.NumberSetting(
            "trail_len", "Trail Length", "Number of 3D ribbon points kept behind each projectile.",
            "Visual", 8.0D, 48.0D, 22.0D, 2.0D, "pts"
    ));
    public final Setting.ColorSetting trajectoryColor = register(new Setting.ColorSetting(
            "traj_color", "Trajectory Color", "Color, opacity, and chroma for the predicted path & trails.",
            "Visual", 0x38BDF8, 90, false
    ));
    public final Setting.ColorSetting targetHitColor = register(new Setting.ColorSetting(
            "hit_color", "Entity Hit Color", "Highlight color when the predicted projectile will strike a player.",
            "Visual", 0xEF4444, 100, false
    ));
    public final Setting.NumberSetting lineWidth = register(new Setting.NumberSetting(
            "width", "Line Thickness", "Stroke width of the trajectory curve and trails.",
            "Visual", 1.2D, 5.0D, 2.2D, 0.2D, "px"
    ));
    public final Setting.BoolSetting glow = register(new Setting.BoolSetting(
            "glow", "Trail & Impact Glow", "Adds a soft additive glow to projectile trails and landing rings.",
            "Visual", true
    ));
    public final Setting.BoolSetting preview = addPreviewSetting(
            "Previews a sample bow landing arc in front of you even without holding a bow."
    );

    private final Map<Object, List<double[]>> projectileTrails = new WeakHashMap<Object, List<double[]>>();

    public TrajectoriesModule() {
        super(
                "trajectories",
                "Bow & Fireball Arc",
                Category.VISUALS,
                "Pre-render landing trajectories, impact rings, and glowing 3D arrow/fireball trails.",
                "ON: Simulates tick-by-tick ballistic physics and block/entity intersections for Bows (with optional Ghost Bow Charge), Fireballs (with blast landing ring), Ender Pearls, Snowballs, and Eggs. Highlights the landing ring when a player is in the path.\n" +
                "Also renders smooth tapered 3D trails behind in-flight arrows and fireballs."
        );
    }

    @Override
    public void onRender3D(Minecraft client, float tickDelta, double camX, double camY, double camZ) {
        if (!isEnabled() && !preview.get()) return;
        if (client == null || client.player == null || client.world == null || !SlateWorldUtil.matricesValid) return;

        if (predictTrajectory.get() || preview.get()) {
            renderHeldTrajectory(client, tickDelta, camX, camY, camZ);
        }
        if (isEnabled() && flightTrails.get()) {
            renderInFlightTrails(client, tickDelta, camX, camY, camZ);
        }
    }

    private void renderHeldTrajectory(Minecraft client, float tickDelta, double camX, double camY, double camZ) {
        Object held = SlateWorldUtil.getHeldItem(client.player);
        String name = (held != null) ? held.toString().toLowerCase() : "";

        boolean isBow = name.contains("item.bow");
        boolean isFireball = fireballArc.get() && (name.contains("fireball") || name.contains("firecharge"));
        boolean isThrowable = name.contains("enderpearl") || name.contains("snowball") || name.contains("egg");

        if (!isBow && !isFireball && !isThrowable) {
            if (!preview.get()) return;
            isBow = true;
        }

        double speed;
        double gravity;
        double drag;
        double impactRingRad = 0.42D;
        int maxSteps = 75;

        if (isBow) {
            int charge = SlateWorldUtil.getBowChargeTicks(client.player);
            if (charge <= 0 && !ghostBowCharge.get() && !preview.get()) return;
            float pull = (charge <= 0) ? 1.0F : Math.min(1.0F, (charge - tickDelta) / 20.0F);
            pull = (pull * pull + pull * 2.0F) / 3.0F;
            if (pull < 0.1F) pull = 0.1F;
            speed = pull * 3.0D;
            gravity = 0.05D;
            drag = 0.99D;
        } else if (isFireball) {
            speed = 1.65D;
            gravity = 0.0D; // Fireballs fly straight!
            drag = 1.0D;
            impactRingRad = 1.35D; // Bedwars fireball blast zone preview
            maxSteps = 48;
        } else {
            speed = 1.5D;
            gravity = 0.03D;
            drag = 0.99D;
        }

        double[] fwd = SlateWorldUtil.getCameraForward();
        double[] right = SlateWorldUtil.getCameraRight();

        double posX = camX + right[0] * 0.14D;
        double posY = camY + 1.52D;
        double posZ = camZ + right[2] * 0.14D;

        double velX = fwd[0] * speed;
        double velY = fwd[1] * speed;
        double velZ = fwd[2] * speed;

        List<?> players = SlateWorldUtil.getLoadedPlayers(client);
        List<double[]> pts = new ArrayList<double[]>(maxSteps + 2);
        pts.add(new double[]{posX - camX, posY - camY, posZ - camZ});

        double[] landing = null;
        boolean hitPlayer = false;

        for (int step = 0; step < maxSteps; step++) {
            double nx = posX + velX;
            double ny = posY + velY;
            double nz = posZ + velZ;

            // 1. Check player hitbox intersection
            for (int p = 0; p < players.size(); p++) {
                Object ent = players.get(p);
                if (ent == null || ent == client.player || SlateWorldUtil.isEntityDead(ent)) continue;
                double[] b = SlateWorldUtil.getEntityBounds(ent, tickDelta);
                if (b == null) continue;
                double pad = isFireball ? 0.45D : 0.22D;
                if (nx >= b[0] - pad && nx <= b[3] + pad && ny >= b[1] - pad && ny <= b[4] + pad && nz >= b[2] - pad && nz <= b[5] + pad) {
                    hitPlayer = true;
                    landing = new double[]{nx - camX, ny - camY, nz - camZ};
                    pts.add(landing);
                    break;
                }
            }
            if (hitPlayer) break;

            // 2. Check block intersection
            double[] blockHit = SlateWorldUtil.raytraceBlock(client.world, posX, posY, posZ, nx, ny, nz);
            if (blockHit != null) {
                landing = new double[]{blockHit[0] - camX, blockHit[1] - camY, blockHit[2] - camZ};
                pts.add(landing);
                break;
            }

            posX = nx; posY = ny; posZ = nz;
            velX *= drag;
            velY = velY * drag - gravity;
            velZ *= drag;
            pts.add(new double[]{posX - camX, posY - camY, posZ - camZ});
            if (posY < -10.0D) break;
        }

        if (pts.size() < 2) return;
        Setting.ColorSetting activeColor = hitPlayer ? targetHitColor : trajectoryColor;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LINE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_LINE_SMOOTH);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);

            // Soft glow underpass
            if (glow.get()) {
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
                GL11.glLineWidth(lineWidth.getFloat() + 2.8F);
                int gRgb = activeColor.resolveRgb(0.0F);
                SlateGlState.setColor((Math.round(activeColor.getAlphaFloat() * 75.0F) << 24) | gRgb);
                GL11.glBegin(GL11.GL_LINE_STRIP);
                for (int i = 0; i < pts.size(); i++) {
                    double[] pt = pts.get(i);
                    GL11.glVertex3d(pt[0], pt[1], pt[2]);
                }
                GL11.glEnd();
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            }

            // Crisp trajectory strip
            GL11.glLineWidth(lineWidth.getFloat());
            GL11.glBegin(GL11.GL_LINE_STRIP);
            for (int i = 0; i < pts.size(); i++) {
                float frac = i / (float) pts.size();
                int argb = activeColor.resolveArgb(frac * 0.4F);
                int a = Math.round(((argb >>> 24) & 0xFF) * (1.0F - frac * 0.30F));
                SlateGlState.setColor((a << 24) | (argb & 0xFFFFFF));
                double[] pt = pts.get(i);
                GL11.glVertex3d(pt[0], pt[1], pt[2]);
            }
            GL11.glEnd();

            // Impact Landing Ring
            if (landing != null) {
                int ringArgb = activeColor.resolveArgb(0.0F);
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL11.glLineWidth(lineWidth.getFloat() + 0.6F);
                SlateGlState.setColor(ringArgb);
                int segs = 28;
                GL11.glBegin(GL11.GL_LINE_LOOP);
                for (int s = 0; s < segs; s++) {
                    double ang = (Math.PI * 2.0D * s) / segs;
                    GL11.glVertex3d(landing[0] + Math.cos(ang) * impactRingRad,
                            landing[1] + 0.03D, landing[2] + Math.sin(ang) * impactRingRad);
                }
                GL11.glEnd();
            }
        } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopAttrib();
        }
    }

    private void renderInFlightTrails(Minecraft client, float tickDelta, double camX, double camY, double camZ) {
        List<?> entities = SlateWorldUtil.getLoadedEntities(client);
        int maxPts = trailLength.getInt();

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LINE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_LINE_SMOOTH);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);

            for (int i = 0; i < entities.size(); i++) {
                Object ent = entities.get(i);
                if (ent == null || ent == client.player || SlateWorldUtil.isEntityDead(ent)) continue;
                if (!isTrackedProjectile(ent)) continue;

                double[] b = SlateWorldUtil.getEntityBounds(ent, tickDelta);
                if (b == null) continue;

                List<double[]> trail = projectileTrails.get(ent);
                if (trail == null) {
                    trail = new ArrayList<double[]>(maxPts + 2);
                    projectileTrails.put(ent, trail);
                }

                double[] head = new double[]{b[6], b[7], b[8]};
                if (trail.isEmpty()) {
                    trail.add(head);
                } else {
                    double[] prev = trail.get(trail.size() - 1);
                    double dx = head[0] - prev[0], dy = head[1] - prev[1], dz = head[2] - prev[2];
                    if (dx * dx + dy * dy + dz * dz > 0.0008D) {
                        trail.add(head);
                        while (trail.size() > maxPts) trail.remove(0);
                    }
                }
                if (trail.size() < 2) continue;

                for (int p = 1; p < trail.size(); p++) {
                    float ratio = p / (float) trail.size();
                    int argb = trajectoryColor.resolveArgb(ratio * 0.35F);
                    int a = Math.round(((argb >>> 24) & 0xFF) * ratio);
                    GL11.glLineWidth(1.0F + ratio * lineWidth.getFloat());
                    SlateGlState.setColor((a << 24) | (argb & 0xFFFFFF));
                    double[] p0 = trail.get(p - 1);
                    double[] p1 = trail.get(p);
                    GL11.glBegin(GL11.GL_LINES);
                    GL11.glVertex3d(p0[0] - camX, p0[1] - camY, p0[2] - camZ);
                    GL11.glVertex3d(p1[0] - camX, p1[1] - camY, p1[2] - camZ);
                    GL11.glEnd();
                }
            }
        } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopAttrib();
        }
    }

    /** Identifies arrows, fireballs, pearls, and snowballs reliably even under obfuscation. */
    private static boolean isTrackedProjectile(Object ent) {
        if (SlateWorldUtil.getEntityHealth(ent) >= 0.0F) return false; // Exclude living entities
        double[] b = SlateWorldUtil.getEntityBounds(ent, 1.0F);
        if (b == null) return false;
        double[] mot = SlateWorldUtil.getEntityMotion(ent);
        double speedSq = mot[0] * mot[0] + mot[1] * mot[1] + mot[2] * mot[2];
        if (speedSq < 0.0025D) return false; // Ignore stationary dropped items / ground arrows

        double w = b[9], h = b[10];
        boolean isArrowDim = (Math.abs(w - 0.5D) < 0.05D && Math.abs(h - 0.5D) < 0.05D);
        boolean isFireballDim = (Math.abs(w - 1.0D) < 0.06D && Math.abs(h - 1.0D) < 0.06D)
                || (Math.abs(w - 0.3125D) < 0.04D && Math.abs(h - 0.3125D) < 0.04D);
        boolean isPearlDim = (Math.abs(w - 0.25D) < 0.03D && Math.abs(h - 0.25D) < 0.03D);
        return isArrowDim || isFireballDim || isPearlDim;
    }
}
