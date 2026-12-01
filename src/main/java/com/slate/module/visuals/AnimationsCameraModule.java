package com.slate.module.visuals;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlateHooks;
import net.minecraft.client.Minecraft;

public class AnimationsCameraModule extends Module {
    public final Setting.BoolSetting headPositionFix = register(new Setting.BoolSetting(
            "head_fix", "1.7 Head Position Fix", "Syncs head yaw smoothly to eliminate 1.8.9 head-rotation delay.",
            "General", true
    ));
    public final Setting.BoolSetting parallaxFix = register(new Setting.BoolSetting(
            "parallax_fix", "Parallax Fix (MC-1846)", "Corrects Minecraft 1.8.9's subtle camera depth parallax offset.",
            "General", true
    ));
    public final Setting.BoolSetting blockhit17 = register(new Setting.BoolSetting(
            "blockhit_17", "1.7 Blockhit Visual", "Restores crisp 1.7-style visual sword swing while blocking.",
            "Visual", true
    ));
    public final Setting.BoolSetting centerInventory = register(new Setting.BoolSetting(
            "center_inv", "Center Inventory", "Keeps your inventory centered instead of shifting right with active potions.",
            "General", true
    ));

    public AnimationsCameraModule() {
        super(
                "anims_camera",
                "1.7 Fixes & Camera",
                Category.VISUALS,
                "1.7 Head Position Fix, Parallax Fix (MC-1846), 1.7 Blockhit visual, and Center Inventory.",
                "ON: Activates lightweight, zero-bloat 1.8.9 camera and animation fixes:\n" +
                "- 1.7 Head Position Fix: Synchronizes head yaw on render & pick passes.\n" +
                "- Parallax Fix (MC-1846): Corrects 1.8.9 camera eye-offset parallax.\n" +
                "- 1.7 Blockhit Visual: Smooth visual sword block-swing presentation.\n" +
                "- Center Inventory: Prevents potion effects from pushing inventory screens off-center."
        );
        setEnabled(true);
    }

    @Override
    public void onClientTick(Minecraft client) {
        SlateHooks.headFixActive = isEnabled() && headPositionFix.get();
        SlateHooks.parallaxFixActive = isEnabled() && parallaxFix.get();
        SlateHooks.blockhit17Active = isEnabled() && blockhit17.get();
        SlateHooks.centerInventoryActive = isEnabled() && centerInventory.get();
    }

    @Override
    public void onDisable() {
        SlateHooks.headFixActive = false;
        SlateHooks.parallaxFixActive = false;
        SlateHooks.blockhit17Active = false;
        SlateHooks.centerInventoryActive = false;
    }
}
