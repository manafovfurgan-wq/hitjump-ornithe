package com.slate.module.movement;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlateHooks;
import com.slate.core.SlateInput;
import com.slate.core.SlatePlayerUtil;
import com.slate.render.SlateWorldUtil;
import net.minecraft.client.Minecraft;

public class ToggleSprintModule extends Module {
    public final Setting.BoolSetting cancelInvis = register(new Setting.BoolSetting(
            "cancel_invis", "Cancel While Invisible", "Stops auto-sprinting when invisible so sprint particles don't give you away in Bedwars.",
            "General", false
    ));
    public final Setting.KeybindSetting toggleLockKey = register(new Setting.KeybindSetting(
            "lock_key", "Sprint Lock Key", "Optional in-game key to pause/resume sprint lock without turning off the module.",
            "General", 0
    ));

    private boolean sprintLocked = true;

    public ToggleSprintModule() {
        super(
                "toggle_sprint",
                "Toggle Sprint",
                Category.MOVEMENT,
                "Reliable always-on sprinting whenever moving forward, with optional Invis pause.",
                "ON: Holds Minecraft's native Sprint keybinding down and maintains sprint state whenever you press W (and aren't sneaking), fixing the v7.0 non-functional sprint bug.\n" +
                "Attributes: Cancel While Invisible (hides sprint particles during Bedwars invis rushes) and optional Sprint Lock Key."
        );
    }

    @Override
    public String getHudSuffix() {
        return sprintLocked ? "Locked" : "Paused";
    }

    @Override
    public void onEnable() {
        sprintLocked = true;
    }

    @Override
    public void onClientTick(Minecraft client) {
        if (client == null || client.player == null) return;

        if (client.screen == null && toggleLockKey.getKeyCode() != 0 && SlateInput.isJustPressed(toggleLockKey.getKeyCode())) {
            sprintLocked = !sprintLocked;
        }

        boolean invisBlocked = cancelInvis.get() && SlateWorldUtil.isEntityInvisible(client.player);
        boolean active = sprintLocked && !invisBlocked;
        SlateHooks.toggleSprintActive = active;

        if (active) {
            SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_SPRINT, true);
            if (SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_FORWARD)
                    && !SlatePlayerUtil.isSneaking(client.player)) {
                SlatePlayerUtil.setSprinting(client.player, true);
            }
        } else {
            boolean phys = SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_SPRINT);
            SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_SPRINT, phys);
        }
    }

    @Override
    public void onDisable() {
        SlateHooks.toggleSprintActive = false;
        Minecraft client = com.slate.core.SlateRenderBridge.cachedClient;
        if (client != null) {
            boolean phys = SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_SPRINT);
            SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_SPRINT, phys);
        }
    }
}
