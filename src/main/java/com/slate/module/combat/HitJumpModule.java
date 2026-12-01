package com.slate.module.combat;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlatePlayerUtil;
import net.minecraft.client.Minecraft;

import java.util.Random;

public class HitJumpModule extends Module {
    public final Setting.ModeSetting triggerTarget = register(new Setting.ModeSetting(
            "target", "Trigger Target", "Only jump-reset when an enemy player is nearby, or on any damage.",
            "General", 0, "Players Only", "Any Damage"
    ));
    public final Setting.NumberSetting frequency = register(new Setting.NumberSetting(
            "frequency", "Jump Frequency", "Probability of performing a jump reset on each hit.",
            "General", 10.0D, 100.0D, 85.0D, 5.0D, "%"
    ));
    public final Setting.NumberSetting latencyTicks = register(new Setting.NumberSetting(
            "latency", "Jump Latency", "Delay in ticks (0t = instant) before triggering the jump.",
            "General", 0.0D, 4.0D, 0.0D, 1.0D, "t"
    ));
    public final Setting.NumberSetting checkRange = register(new Setting.NumberSetting(
            "range", "Enemy Check Range", "Max distance to check for an attacking player in Players Only mode.",
            "General", 3.0D, 10.0D, 6.0D, 0.5D, "m"
    ));
    public final Setting.BoolSetting waterCheck = register(new Setting.BoolSetting(
            "water_check", "Water Check", "Disables jump reset while swimming in water.",
            "General", true
    ));

    private final Random rng = new Random();
    private int pendingJumpDelay = -1;
    private boolean forcedJumpDown = false;

    public HitJumpModule() {
        super(
                "hitjump",
                "HitJump (Jump Reset)",
                Category.COMBAT,
                "Times a jump right on incoming hits to naturally reduce knockback.",
                "ON: Watches for incoming damage ticks while grounded and presses Space according to your configured Jump Frequency and Jump Latency.\n" +
                "Attributes: Trigger Target (Players Only / Any Damage), Jump Frequency (%), Jump Latency (ticks), Enemy Check Range, and Water Check."
        );
    }

    @Override
    public String getHudSuffix() {
        return frequency.getInt() + "%";
    }

    @Override
    public void onClientTick(Minecraft client) {
        if (client == null || client.player == null || client.screen != null) {
            releaseForcedJump(client);
            return;
        }

        if (forcedJumpDown) {
            releaseForcedJump(client);
        }

        if (pendingJumpDelay == 0) {
            pendingJumpDelay = -1;
            if (SlatePlayerUtil.isOnGround(client.player) && !(waterCheck.get() && SlatePlayerUtil.isInWater(client.player))) {
                SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_JUMP, true);
                forcedJumpDown = true;
            }
            return;
        } else if (pendingJumpDelay > 0) {
            pendingJumpDelay--;
            return;
        }

        if (!SlatePlayerUtil.didTakeDamageThisTick()) return;
        if (!SlatePlayerUtil.isOnGround(client.player)) return;
        if (waterCheck.get() && SlatePlayerUtil.isInWater(client.player)) return;

        if (triggerTarget.getIndex() == 0) {
            if (SlatePlayerUtil.findClosestEnemyInRange(client, checkRange.get(), true, false) == null) return;
        }

        if (rng.nextInt(100) < frequency.getInt()) {
            int delay = latencyTicks.getInt();
            if (delay <= 0) {
                SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_JUMP, true);
                forcedJumpDown = true;
            } else {
                pendingJumpDelay = delay;
            }
        }
    }

    @Override
    public void onDisable() {
        pendingJumpDelay = -1;
        releaseForcedJump(com.slate.core.SlateRenderBridge.cachedClient);
    }

    private void releaseForcedJump(Minecraft client) {
        if (!forcedJumpDown) return;
        forcedJumpDown = false;
        if (client != null) {
            boolean phys = SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_JUMP);
            SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_JUMP, phys);
        }
    }
}
