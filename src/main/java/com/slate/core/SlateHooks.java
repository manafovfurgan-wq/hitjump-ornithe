package com.slate.core;

import com.slate.manager.LocalNicker;
import net.minecraft.client.Minecraft;

public class SlateHooks {
    // Fast Mixin gate flags updated by active modules (zero map lookups in hot render paths)
    public static volatile boolean lockHotbarScroll = false;
    public static volatile boolean hideVanillaNametags = false;
    public static volatile boolean hideVanillaScoreboard = false;
    public static volatile boolean fullbrightActive = false;
    public static volatile float fullbrightGamma = 15.0F;
    public static volatile boolean invWalkActive = false;
    public static volatile boolean toggleSprintActive = false;
    public static volatile boolean parallaxFixActive = false;
    public static volatile boolean centerInventoryActive = false;
    public static volatile boolean headFixActive = false;
    public static volatile boolean blockhit17Active = false;

    public static void onSyncHeadYaw() {
        if (!headFixActive) return;
        Minecraft mc = SlateRenderBridge.cachedClient;
        if (mc == null || mc.player == null) return;
        // Ensures smooth yaw synchronization on pick & renderWorld passes
        try {
            java.lang.reflect.Field yawF = null;
            java.lang.reflect.Field headF = null;
            Class<?> c = mc.player.getClass();
            while (c != null && c != Object.class && !c.getName().startsWith("java.")) {
                for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType() != float.class) continue;
                    String fn = f.getName().toLowerCase();
                    if (fn.equals("yaw") || fn.equals("rotationyaw")) yawF = f;
                    else if (fn.equals("headyaw") || fn.equals("rotationyawhead")) headF = f;
                }
                c = c.getSuperclass();
            }
            if (yawF != null && headF != null) {
                yawF.setAccessible(true);
                headF.setAccessible(true);
                headF.setFloat(mc.player, yawF.getFloat(mc.player));
            }
        } catch (Throwable ignored) {}
    }

    public static void onTransformCameraHead(float tickDelta) {
        if (parallaxFixActive) {
            org.lwjgl.opengl.GL11.glTranslated(0.0D, 0.0D, 0.05D);
        }
    }

    public static void onTransformCameraTail(float tickDelta) {
        // Reserved for post-camera smoothing hooks
    }

    public static void onClientTick(Minecraft client) {
        if (client == null) return;
        SlatePlayerUtil.updateTickState(client);
        LocalNicker.get().refreshRealName(client);
        SlateInput.pollClientHotkeys(client);
        SlateClient.get().onClientTick(client);
    }

    public static void onRenderHud(Minecraft client, int screenW, int screenH, float tickDelta) {
        if (client == null || client.player == null) return;
        com.slate.hud.SlateHudRenderer.onRenderFrame();
        SlateGlState.push2D();
        try {
            SlateClient.get().onRender2D(client, screenW, screenH, tickDelta);
        } finally {
            SlateGlState.pop2D();
        }
    }

    public static void onRenderWorld(Minecraft client, float tickDelta, double camX, double camY, double camZ) {
        if (client == null || client.player == null || client.world == null) return;
        SlateGlState.push3D();
        try {
            SlateClient.get().onRender3D(client, tickDelta, camX, camY, camZ);
        } finally {
            SlateGlState.pop3D();
        }
    }

    public static void onChatReceived(String rawFormatted) {
        if (rawFormatted == null || rawFormatted.isEmpty()) return;
        String clean = stripFormatting(rawFormatted);
        SlateClient.get().onChatMessage(rawFormatted, clean);
    }

    public static String sanitizeDisplayText(String raw) {
        return LocalNicker.get().sanitize(raw);
    }

    public static boolean shouldCancelHotbarScroll() {
        return lockHotbarScroll;
    }

    public static boolean shouldCancelVanillaNametag() {
        return hideVanillaNametags;
    }

    public static boolean shouldCancelVanillaScoreboard() {
        return hideVanillaScoreboard;
    }

    public static String stripFormatting(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\u00A7' && i + 1 < s.length()) {
                i++;
                continue;
            }
            out.append(c);
        }
        return out.toString();
    }
}
