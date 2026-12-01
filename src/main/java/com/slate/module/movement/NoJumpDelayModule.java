package com.slate.module.movement;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlatePlayerUtil;
import net.minecraft.client.Minecraft;

public class NoJumpDelayModule extends Module {
    public final Setting.NumberSetting jumpCooldownCap = register(new Setting.NumberSetting(
            "cap", "Jump Cooldown Cap", "Caps the internal jump delay timer in ticks (0t = instant continuous sprint-jumping).",
            "General", 0.0D, 10.0D, 0.0D, 1.0D, "t"
    ));

    public NoJumpDelayModule() {
        super(
                "no_jump_delay",
                "NoJumpDelay",
                Category.MOVEMENT,
                "Removes or caps the 10-tick jump delay when holding Space.",
                "ON: Caps Minecraft's internal living-entity jump delay timer to your chosen tick value (default 0t), letting you sprint-jump continuously up stairs or under 2-block ceilings without delay.\n" +
                "OFF: Restores vanilla 10-tick jump cooldown."
        );
    }

    @Override
    public String getHudSuffix() {
        return jumpCooldownCap.getInt() + "t";
    }

    @Override
    public void onClientTick(Minecraft client) {
        if (client == null || client.player == null) return;
        SlatePlayerUtil.capJumpDelay(client, jumpCooldownCap.getInt());
    }
}
