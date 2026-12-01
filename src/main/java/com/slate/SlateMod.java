package com.slate;

import com.slate.core.SlateClient;
import com.slate.manager.MacroManager;
import com.slate.manager.ProfileManager;
import net.fabricmc.api.ClientModInitializer;

public class SlateMod implements ClientModInitializer {
    private static boolean booted = false;

    @Override
    public void onInitializeClient() {
        bootstrap();
    }

    public static void bootstrap() {
        if (booted) return;
        booted = true;
        SlateClient.get().init();
        MacroManager.get().init();
        ProfileManager.get().init();
    }
}
