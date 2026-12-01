package com.slate.mixin;

import com.slate.SlateMod;
import com.slate.core.SlateHooks;
import com.slate.core.SlateRenderBridge;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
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
}
