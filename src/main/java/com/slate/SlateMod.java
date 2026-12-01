package com.slate;

import com.slate.core.SlateClient;
import com.slate.core.SlateInput;
import com.slate.core.SlateRenderBridge;
import com.slate.manager.MacroManager;
import com.slate.manager.ProfileManager;
import com.slate.module.visuals.Esp2DModule;
import com.slate.module.visuals.HitboxModule;
import com.slate.module.visuals.InvisibleHitboxModule;
import com.slate.ui.SlateClickGuiScreen;
import com.slate.ui.SlateGuiHelper;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;

public class SlateMod implements ClientModInitializer {
    private static boolean booted = false;

    @Override
    public void onInitializeClient() {
        bootstrap();
    }

    public static void bootstrap() {
        if (booted) return;
        booted = true;

        SlateClient client = SlateClient.get();
        client.init();

        // Wave 3 Batch 1 — Visuals
        client.registerModule(new Esp2DModule());
        client.registerModule(new HitboxModule());
        client.registerModule(new InvisibleHitboxModule());

        MacroManager.get().init();
        ProfileManager.get().init();

        SlateInput.setMenuOpenAction(new Runnable() {
            @Override
            public void run() {
                Minecraft mc = SlateRenderBridge.cachedClient;
                if (mc != null && mc.screen == null) {
                    SlateGuiHelper.openScreen(mc, new SlateClickGuiScreen());
                }
            }
        });
    }
}
