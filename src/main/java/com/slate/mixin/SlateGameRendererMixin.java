package com.slate.mixin;

import com.slate.core.SlateHooks;
import com.slate.core.SlateRenderBridge;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class SlateGameRendererMixin {

    @Inject(method = "pick", at = @At("HEAD"), require = 0)
    private void slate$onPickHead(float tickDelta, CallbackInfo ci) {
        SlateHooks.onSyncHeadYaw();
    }

    @Inject(method = "renderWorld(FJ)V", at = @At("HEAD"), require = 0)
    private void slate$onRenderWorldHead(float tickDelta, long limitTime, CallbackInfo ci) {
        SlateHooks.onSyncHeadYaw();
    }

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

    @Inject(method = "transformCamera", at = @At("HEAD"), require = 0)
    private void slate$onTransformCameraHead(float tickDelta, CallbackInfo ci) {
        SlateHooks.onTransformCameraHead(tickDelta);
    }

    @Inject(method = "transformCamera", at = @At("TAIL"), require = 0)
    private void slate$onTransformCameraTail(float tickDelta, CallbackInfo ci) {
        SlateHooks.onTransformCameraTail(tickDelta);
    }
}
