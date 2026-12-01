package com.slate.mixin;

import com.slate.core.SlateRenderBridge;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class SlateGameRendererMixin {

    @Inject(method = "renderWorld(IFJ)V", at = @At(value = "CONSTANT", args = "stringValue=hand"), require = 0)
    private void slate$onRenderWorldBeforeHand(int pass, float tickDelta, long limitTime, CallbackInfo ci) {
        SlateRenderBridge.renderWorldPass(tickDelta);
    }

    @Inject(method = "renderWorldPass(IFJ)V", at = @At(value = "CONSTANT", args = "stringValue=hand"), require = 0)
    private void slate$onRenderWorldPassBeforeHand(int pass, float tickDelta, long limitTime, CallbackInfo ci) {
        SlateRenderBridge.renderWorldPass(tickDelta);
    }

    @Inject(method = "renderWorld(FJ)V", at = @At("TAIL"), require = 0)
    private void slate$onRenderWorldTail(float tickDelta, long limitTime, CallbackInfo ci) {
        SlateRenderBridge.renderHudPass(tickDelta);
    }
}
