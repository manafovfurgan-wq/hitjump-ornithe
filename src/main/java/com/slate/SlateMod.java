package com.slate;

import com.slate.coach.CoachAnalytics;
import com.slate.core.SlateClient;
import com.slate.core.SlateInput;
import com.slate.core.SlateRenderBridge;
import com.slate.manager.MacroManager;
import com.slate.manager.ProfileManager;
import com.slate.module.coach.BedwarsCoachModule;
import com.slate.module.coach.FocusArrowsModule;
import com.slate.module.combat.AimAssistModule;
import com.slate.module.combat.AutoClickerModule;
import com.slate.module.combat.HitJumpModule;
import com.slate.module.combat.InstantWTapModule;
import com.slate.module.combat.NoHitDelayModule;
import com.slate.module.hud.CpsModule;
import com.slate.module.hud.FpsModule;
import com.slate.module.hud.KeystrokesModule;
import com.slate.module.hud.PaperDollModule;
import com.slate.module.hud.ParodyHudModule;
import com.slate.module.hud.PotionHudModule;
import com.slate.module.hud.ScoreboardModule;
import com.slate.module.movement.GodPlaceModule;
import com.slate.module.movement.InvWalkModule;
import com.slate.module.movement.NoJumpDelayModule;
import com.slate.module.movement.ScrollLockModule;
import com.slate.module.movement.ToggleSprintModule;
import com.slate.module.visuals.AnimationsCameraModule;
import com.slate.module.visuals.BlockOverlayModule;
import com.slate.module.visuals.CosmeticsModule;
import com.slate.module.visuals.Esp2DModule;
import com.slate.module.visuals.FullbrightModule;
import com.slate.module.visuals.HitColorModule;
import com.slate.module.visuals.HitboxModule;
import com.slate.module.visuals.InvisibleHitboxModule;
import com.slate.module.visuals.NametagsModule;
import com.slate.module.visuals.TeammateLocatorModule;
import com.slate.module.visuals.TimeWeatherModule;
import com.slate.module.visuals.TrajectoriesModule;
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

        // Combat
        client.registerModule(new HitJumpModule());
        client.registerModule(new NoHitDelayModule());
        client.registerModule(new InstantWTapModule());
        client.registerModule(new AutoClickerModule());
        client.registerModule(new AimAssistModule());

        // Movement & Building
        client.registerModule(new NoJumpDelayModule());
        client.registerModule(new InvWalkModule());
        client.registerModule(new ToggleSprintModule());
        client.registerModule(new ScrollLockModule());
        client.registerModule(new GodPlaceModule());

        // Visuals & Render
        client.registerModule(new Esp2DModule());
        client.registerModule(new HitboxModule());
        client.registerModule(new InvisibleHitboxModule());
        client.registerModule(new BlockOverlayModule());
        client.registerModule(new NametagsModule());
        client.registerModule(new TeammateLocatorModule());
        client.registerModule(new TrajectoriesModule());
        client.registerModule(new FullbrightModule());
        client.registerModule(new TimeWeatherModule());
        client.registerModule(new HitColorModule());
        client.registerModule(new AnimationsCameraModule());
        client.registerModule(new CosmeticsModule());

        // Modular HUD Suite
        client.registerModule(new FpsModule());
        client.registerModule(new CpsModule());
        client.registerModule(new KeystrokesModule());
        client.registerModule(new PotionHudModule());
        client.registerModule(new PaperDollModule());
        client.registerModule(new ParodyHudModule());
        client.registerModule(new ScoreboardModule());

        // Bedwars Coach 2.0 & Focus Arrows
        client.registerModule(new BedwarsCoachModule());
        client.registerModule(new FocusArrowsModule());

        CoachAnalytics.get().init();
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
