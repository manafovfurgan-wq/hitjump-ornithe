package com.slate.module.combat;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlatePlayerUtil;
import net.minecraft.client.Minecraft;

public class NoHitDelayModule extends Module {
    public final Setting.NumberSetting hitDelayCap = register(new Setting.NumberSetting(
            "cap", "Hit Delay Cap", "Maximum post-miss attack cooldown in ticks (0t removes the 1.8.9 miss penalty).",
            "General", 0.0D, 10.0D, 0.0D, 1.0D, "t"
    ));

    public NoHitDelayModule() {
        super(
                "no_hit_delay",
                "NoHitDelay",
                Category.COMBAT,
                "Removes or caps the 1.8.9 10-tick attack delay after a missed click.",
                "ON: Caps Minecraft's internal post-miss attack cooldown timer to your configured tick value (0t = 1.7-style instant recovery after missing a swing).\n" +
                "OFF: Restores vanilla 1.8.9 10-tick post-miss delay."
        );
    }

    @Override
    public String getHudSuffix() {
        return hitDelayCap.getInt() + "t";
    }

    @Override
    public void onClientTick(Minecraft client) {
        if (client == null || client.player == null) return;
        SlatePlayerUtil.capAttackCooldown(client, hitDelayCap.getInt());
    }
}
