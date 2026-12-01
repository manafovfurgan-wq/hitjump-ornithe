package com.slate.mixin;

import com.slate.SlateMod;
import com.slate.core.SlateHooks;
import com.slate.core.SlateRenderBridge;
import net.minecraft.client.Minecraft;
import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class SlateMinecraftMixin {

    @Inject(method = "tick", at = @At("TAIL"), require = 0)
    private void slate$onClientTick(CallbackInfo ci) {
        Minecraft mc = (Minecraft) (Object) this;
        SlateMod.bootstrap();
        SlateRenderBridge.updateClient(mc);
        SlateHooks.onClientTick(mc);
    }

    // Intercepts the raw LWJGL wheel read inside Minecraft.tick() before hotbar slots can ever change
    @Redirect(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;getEventDWheel()I"),
            require = 0
    )
    private int slate$redirectHotbarScrollWheel() {
        int wheel = Mouse.getEventDWheel();
        Minecraft mc = (Minecraft) (Object) this;
        if (SlateHooks.shouldCancelHotbarScroll() && mc.screen == null) {
            return 0;
        }
        return wheel;
    }
}
