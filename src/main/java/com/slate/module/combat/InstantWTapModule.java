package com.slate.module.combat;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlatePlayerUtil;
import com.slate.render.SlateWorldUtil;
import net.minecraft.client.Minecraft;

import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

public class InstantWTapModule extends Module {
    public final Setting.NumberSetting frequency = register(new Setting.NumberSetting(
            "frequency", "Trigger Frequency", "Chance (%) to trigger an instant W-tap reset on each combat hit.",
            "General", 10.0D, 100.0D, 100.0D, 5.0D, "%"
    ));
    public final Setting.NumberSetting triggerDistance = register(new Setting.NumberSetting(
            "distance", "Trigger Distance", "Maximum distance to the target to trigger instant W-tap.",
            "General", 2.0D, 5.5D, 3.6D, 0.1D, "m"
    ));
    public final Setting.NumberSetting releaseTicks = register(new Setting.NumberSetting(
            "release_ticks", "Release Duration", "How briefly W is released before instantly resuming (1t = fastest possible).",
            "General", 1.0D, 4.0D, 1.0D, 1.0D, "t"
    ));
    public final Setting.NumberSetting cooldownMs = register(new Setting.NumberSetting(
            "cooldown", "Reset Cooldown", "Minimum milliseconds between consecutive W-tap sprint resets.",
            "General", 120.0D, 750.0D, 320.0D, 20.0D, "ms"
    ));
    public final Setting.BoolSetting requireLmb = register(new Setting.BoolSetting(
            "require_lmb", "Require LMB / Attack", "Only triggers while actively attacking (holding or spamming LMB).",
            "General", true
    ));
    public final Setting.BoolSetting smartHitDetect = register(new Setting.BoolSetting(
            "smart_hit", "Smart Hit Detect", "Triggers right when the opponent takes damage instead of every click.",
            "General", true
    ));

    private final Random rng = new Random();
    private final Map<Object, Float> enemyPrevHp = new WeakHashMap<Object, Float>();
    private int releasingTicksLeft = 0;
    private long lastTriggerMs = 0L;

    public InstantWTapModule() {
        super(
                "instant_wtap",
                "Instant W-Tap",
                Category.COMBAT,
                "Ultra-fast W release & resume while holding W in combat to reset sprint knockback.",
                "ON: While you hold W and fight an enemy within Trigger Distance, Instant W-Tap briefly releases forward movement & sprint for the shortest possible window (default 1 tick) and immediately resumes holding W to maximize sprint-reset knockback.\n" +
                "Attributes: Trigger Frequency (%), Trigger Distance (m), Release Duration (ticks), Reset Cooldown (ms), Require LMB, and Smart Hit Detect."
        );
    }

    @Override
    public String getHudSuffix() {
        return releaseTicks.getInt() + "t " + frequency.getInt() + "%";
    }

    @Override
    public void onClientTick(Minecraft client) {
        if (client == null || client.player == null || client.screen != null) {
            restoreForward(client);
            return;
        }

        // Step 1: Finish an active instant W release and immediately resume W
        if (releasingTicksLeft > 0) {
            releasingTicksLeft--;
            if (releasingTicksLeft == 0) {
                restoreForward(client);
            } else {
                SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_FORWARD, false);
                SlatePlayerUtil.setSprinting(client.player, false);
            }
            return;
        }

        // Step 2: Only operate when player is physically holding W
        if (!SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_FORWARD)) return;
        if (requireLmb.get() && !SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_ATTACK)) return;

        Object target = SlatePlayerUtil.findClosestEnemyInRange(client, triggerDistance.get(), true, false);
        if (target == null) return;

        boolean hitConfirmed = !smartHitDetect.get();
        float curHp = SlateWorldUtil.getEntityHealth(target);
        if (curHp >= 0.0F) {
            Float prev = enemyPrevHp.get(target);
            if (prev != null && curHp < prev.floatValue() - 0.05F) {
                hitConfirmed = true;
            }
            enemyPrevHp.put(target, Float.valueOf(curHp));
        }

        long now = System.currentTimeMillis();
        if (!hitConfirmed || (now - lastTriggerMs) < cooldownMs.getInt()) return;
        if (rng.nextInt(100) >= frequency.getInt()) return;

        // Instant release -> next tick immediately restores W!
        lastTriggerMs = now;
        releasingTicksLeft = Math.max(1, releaseTicks.getInt());
        SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_FORWARD, false);
        SlatePlayerUtil.setSprinting(client.player, false);
    }

    @Override
    public void onDisable() {
        restoreForward(com.slate.core.SlateRenderBridge.cachedClient);
    }

    private void restoreForward(Minecraft client) {
        releasingTicksLeft = 0;
        if (client != null) {
            boolean physW = SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_FORWARD);
            SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_FORWARD, physW);
        }
    }
}
