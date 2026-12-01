package com.slate.module.movement;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlateHooks;
import com.slate.core.SlateInput;
import net.minecraft.client.Minecraft;

public class ScrollLockModule extends Module {
    public final Setting.BoolSetting onlyWhileHoldingKey = register(new Setting.BoolSetting(
            "hold_mode", "Only While Holding Key", "If OFF, scroll wheel is always locked while enabled. If ON, only locks while holding Lock Key.",
            "General", false
    ));
    public final Setting.KeybindSetting holdLockKey = register(new Setting.KeybindSetting(
            "hold_key", "Hold Lock Key", "Key or mouse button to hold when 'Only While Holding Key' is ON.",
            "General", SlateInput.encodeMouseButton(1) // Default: RMB
    ));

    public ScrollLockModule() {
        super(
                "scroll_lock",
                "Hotbar Scroll Lock",
                Category.MOVEMENT,
                "True mouse-wheel hotbar lock — stops scroll inputs completely even during RMB spam.",
                "ON: Intercepts Mouse.getEventDWheel() directly inside Minecraft's tick loop via Mixin before the hotbar slot can ever change. Unlike snap-back workarounds, spamming RMB while brushing the scroll wheel will NEVER click or flicker neighboring slots.\n" +
                "Number keys (1-9) and GUI scrolling remain 100% functional."
        );
    }

    @Override
    public String getHudSuffix() {
        return onlyWhileHoldingKey.get() ? "Hold" : "Always";
    }

    @Override
    public void onClientTick(Minecraft client) {
        if (client == null || client.player == null) {
            SlateHooks.lockHotbarScroll = false;
            return;
        }
        if (onlyWhileHoldingKey.get()) {
            SlateHooks.lockHotbarScroll = SlateInput.isBindDown(holdLockKey.getKeyCode());
        } else {
            SlateHooks.lockHotbarScroll = true;
        }
    }

    @Override
    public void onDisable() {
        SlateHooks.lockHotbarScroll = false;
    }
}
