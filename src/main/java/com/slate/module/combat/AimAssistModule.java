package com.slate.module.combat;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlatePlayerUtil;
import com.slate.render.SlateWorldUtil;
import net.minecraft.client.Minecraft;

import java.util.List;

public class AimAssistModule extends Module {
    public final Setting.NumberSetting hSpeed = register(new Setting.NumberSetting(
            "h_speed", "Horizontal Speed", "Smooth horizontal tracking speed.",
            "General", 5.0D, 100.0D, 38.0D, 1.0D, ""
    ));
    public final Setting.NumberSetting vSpeed = register(new Setting.NumberSetting(
            "v_speed", "Vertical Speed", "Smooth vertical tracking speed (0 = horizontal only).",
            "General", 0.0D, 60.0D, 0.0D, 1.0D, ""
    ));
    public final Setting.NumberSetting range = register(new Setting.NumberSetting(
            "range", "Target Range", "Maximum distance to track enemy players.",
            "General", 2.5D, 6.5D, 4.3D, 0.1D, "m"
    ));
    public final Setting.NumberSetting maxAngle = register(new Setting.NumberSetting(
            "fov", "Max Angle (FOV)", "Maximum angle from your crosshair for AimAssist to engage.",
            "General", 15.0D, 180.0D, 75.0D, 5.0D, "deg"
    ));
    public final Setting.BoolSetting clickOnly = register(new Setting.BoolSetting(
            "click_only", "Hold LMB Only", "Only guides aim while holding Left Mouse Button.",
            "General", true
    ));
    public final Setting.BoolSetting weaponsOnly = register(new Setting.BoolSetting(
            "weapons_only", "Weapons Only", "Only activates while holding a sword, axe, or stick.",
            "General", true
    ));
    public final Setting.BoolSetting ignoreTeammates = register(new Setting.BoolSetting(
            "ignore_teams", "Ignore Teammates", "Never tracks players on your own team.",
            "Render", true
    ));
    public final Setting.BoolSetting ignoreInvisibles = register(new Setting.BoolSetting(
            "ignore_invis", "Ignore Invisibles", "Does not lock onto invisible players.",
            "Render", true
    ));
    public final Setting.ModeSetting priority = register(new Setting.ModeSetting(
            "priority", "Target Priority", "Choose whether to track the closest crosshair angle or closest distance.",
            "General", 0, "Closest Angle", "Closest Distance"
    ));

    private long lastFrameNanos = 0L;

    public AimAssistModule() {
        super(
                "aim_assist",
                "AimAssist",
                Category.COMBAT,
                "Frame-delta smooth crosshair tracking with FOV, Range, and Team/Weapon filters.",
                "ON: Gently interpolates your camera yaw (and optionally pitch) toward eligible players inside your FOV and Target Range using real frame-delta timing for silky 144Hz+ smoothness.\n" +
                "Attributes: Horizontal/Vertical Speed, Target Range, Max Angle (FOV), Hold LMB Only, Weapons Only, Ignore Teammates, Ignore Invisibles, and Target Priority."
        );
    }

    @Override
    public String getHudSuffix() {
        return hSpeed.getInt() + " | " + String.format("%.1fm", range.get());
    }

    @Override
    public void onRender3D(Minecraft client, float tickDelta, double camX, double camY, double camZ) {
        long now = System.nanoTime();
        float dt = (lastFrameNanos == 0L) ? 0.016F : Math.min(0.05F, (now - lastFrameNanos) / 1_000_000_000.0F);
        lastFrameNanos = now;

        if (!isEnabled() || client == null || client.player == null || client.screen != null) return;
        if (clickOnly.get() && !SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_ATTACK)) return;
        if (weaponsOnly.get() && !SlatePlayerUtil.isHoldingWeapon(client.player)) return;

        double[] myB = SlateWorldUtil.getEntityBounds(client.player, tickDelta);
        if (myB == null) return;
        double eyeX = myB[6];
        double eyeY = myB[1] + 1.62D;
        double eyeZ = myB[8];

        float curYaw = SlatePlayerUtil.getYaw(client.player);
        float curPitch = SlatePlayerUtil.getPitch(client.player);
        double maxR = range.get();
        double maxFov = maxAngle.get();

        List<?> players = SlateWorldUtil.getLoadedPlayers(client);
        float bestYawDiff = 0.0F;
        float bestPitchDiff = 0.0F;
        double bestScore = Double.MAX_VALUE;
        boolean found = false;

        for (int i = 0; i < players.size(); i++) {
            Object p = players.get(i);
            if (p == null || p == client.player || SlateWorldUtil.isEntityDead(p)) continue;
            if (ignoreTeammates.get() && SlateWorldUtil.areTeammates(client.player, p)) continue;
            if (ignoreInvisibles.get() && SlateWorldUtil.isEntityInvisible(p)) continue;

            double[] b = SlateWorldUtil.getEntityBounds(p, tickDelta);
            if (b == null) continue;

            double dx = b[6] - eyeX;
            double dy = (b[1] + b[10] * 0.65D) - eyeY;
            double dz = b[8] - eyeZ;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist > maxR || dist < 0.25D) continue;

            double horiz = Math.sqrt(dx * dx + dz * dz);
            float targetYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
            float targetPitch = (float) (-Math.toDegrees(Math.atan2(dy, horiz)));

            float yawDiff = SlatePlayerUtil.wrapDegrees(targetYaw - curYaw);
            float pitchDiff = targetPitch - curPitch;
            double absAngle = Math.abs(yawDiff);
            if (absAngle > maxFov) continue;

            double score = (priority.getIndex() == 0) ? absAngle : dist;
            if (score < bestScore) {
                bestScore = score;
                bestYawDiff = yawDiff;
                bestPitchDiff = pitchDiff;
                found = true;
            }
        }

        if (!found) return;

        // Deadzone of 1.2 degrees prevents unnatural robotic micro-locking
        float newYaw = curYaw;
        float newPitch = curPitch;

        if (Math.abs(bestYawDiff) > 1.2F) {
            float maxStep = hSpeed.getFloat() * 4.5F * dt;
            float step = Math.max(-maxStep, Math.min(maxStep, bestYawDiff * Math.min(1.0F, 9.0F * dt)));
            newYaw += step;
        }
        if (vSpeed.getFloat() > 0.5F && Math.abs(bestPitchDiff) > 1.5F) {
            float maxVStep = vSpeed.getFloat() * 3.2F * dt;
            float vStep = Math.max(-maxVStep, Math.min(maxVStep, bestPitchDiff * Math.min(1.0F, 7.0F * dt)));
            newPitch += vStep;
        }

        SlatePlayerUtil.setRotation(client.player, newYaw, newPitch);
    }
}
