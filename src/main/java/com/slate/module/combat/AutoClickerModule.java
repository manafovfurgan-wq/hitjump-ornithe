package com.slate.module.combat;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlatePlayerUtil;
import com.slate.render.SlateWorldUtil;
import net.minecraft.client.Minecraft;

import java.util.Random;

public class AutoClickerModule extends Module {
    public final Setting.NumberSetting minCps = register(new Setting.NumberSetting(
            "min_cps", "Min CPS", "Minimum clicks per second.",
            "General", 1.0D, 20.0D, 11.0D, 0.5D, "cps"
    ));
    public final Setting.NumberSetting maxCps = register(new Setting.NumberSetting(
            "max_cps", "Max CPS", "Maximum clicks per second.",
            "General", 1.0D, 20.0D, 15.0D, 0.5D, "cps"
    ));
    public final Setting.BoolSetting holdToClick = register(new Setting.BoolSetting(
            "hold", "Hold to Click", "Only clicks while you are holding down Left Mouse Button.",
            "General", true
    ));
    public final Setting.BoolSetting breakBlocks = register(new Setting.BoolSetting(
            "break_blocks", "Break Blocks", "Automatically pauses AutoClicker when aiming at a block so you can mine beds.",
            "General", true
    ));
    public final Setting.ModeSetting randomization = register(new Setting.ModeSetting(
            "random", "Randomization", "Click interval variance pattern.",
            "General", 1, "Normal", "Extra"
    ));
    public final Setting.NumberSetting jitter = register(new Setting.NumberSetting(
            "jitter", "Jitter", "Optional subtle crosshair micro-jitter while clicking (0 = off).",
            "General", 0.0D, 1.5D, 0.0D, 0.1D, ""
    ));
    public final Setting.BoolSetting weaponsOnly = register(new Setting.BoolSetting(
            "weapons_only", "Weapons Only", "Only activates when holding a sword, axe, or stick.",
            "General", false
    ));

    private final Random rng = new Random();
    private long nextClickMs = 0L;

    public AutoClickerModule() {
        super(
                "autoclicker",
                "AutoClicker",
                Category.COMBAT,
                "Randomized left-click generator with Break Blocks pause, Jitter, and Weapons Only.",
                "ON: Generates randomized left-clicks within your Min/Max CPS range using Minecraft's native attack queue.\n" +
                "Attributes: Min/Max CPS, Hold to Click, Break Blocks (pauses cleanly when mining blocks/beds), Normal/Extra Randomization, Jitter, and Weapons Only."
        );
    }

    @Override
    public String getHudSuffix() {
        int lo = Math.min(minCps.getInt(), maxCps.getInt());
        int hi = Math.max(minCps.getInt(), maxCps.getInt());
        return lo + "-" + hi + " CPS";
    }

    @Override
    public void onRender3D(Minecraft client, float tickDelta, double camX, double camY, double camZ) {
        if (!isEnabled() || client == null || client.player == null || client.screen != null) return;
        if (holdToClick.get() && !SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_ATTACK)) {
            nextClickMs = 0L;
            return;
        }
        if (weaponsOnly.get() && !SlatePlayerUtil.isHoldingWeapon(client.player)) return;
        if (breakBlocks.get() && SlateWorldUtil.getCrosshairBlockHit(client) != null) return;

        long now = System.currentTimeMillis();
        if (nextClickMs == 0L) {
            nextClickMs = now + computeNextDelayMs();
            return;
        }
        if (now >= nextClickMs) {
            SlatePlayerUtil.queueKeyClick(client, SlatePlayerUtil.DEF_ATTACK);
            applyJitter(client.player);
            nextClickMs = now + computeNextDelayMs();
        }
    }

    private long computeNextDelayMs() {
        double lo = Math.min(minCps.get(), maxCps.get());
        double hi = Math.max(minCps.get(), maxCps.get());
        double cps = lo + rng.nextDouble() * Math.max(0.01D, hi - lo);
        if (randomization.getIndex() == 1) {
            // Extra randomization: slight Gaussian clustering + occasional natural dip
            cps += (rng.nextGaussian() * 0.65D);
            if (rng.nextInt(14) == 0) cps *= 0.78D;
        }
        cps = Math.max(1.0D, Math.min(22.0D, cps));
        return Math.max(35L, Math.round(1000.0D / cps));
    }

    private void applyJitter(Object player) {
        float j = jitter.getFloat();
        if (j <= 0.01F || player == null) return;
        float dy = (float) ((rng.nextDouble() - 0.5D) * j * 1.4D);
        float dp = (float) ((rng.nextDouble() - 0.5D) * j * 0.9D);
        SlatePlayerUtil.setRotation(player, SlatePlayerUtil.getYaw(player) + dy, SlatePlayerUtil.getPitch(player) + dp);
    }
}
