package com.slate.core;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class SlateClient {
    public static final String CLIENT_NAME = "Slate.gg";
    public static final String CLIENT_VERSION = "1.0.0";

    // Credits metadata (editable anytime)
    public static String CREDITS_AUTHOR = "Furgan Manafov";
    public static String CREDITS_YOUTUBE = "YouTube: @yourhandle";
    public static String CREDITS_NOTE = "Built clean for 1.8.9 PvP & Bedwars.";

    // Global UI Theme & Menu Preferences
    public static final int THEME_DEFAULT = 0; // Deep Slate + Teal Accent
    public static final int THEME_DARK = 1;    // Pure Obsidian + Crisp White/Cyan
    public static final int THEME_LIGHT = 2;   // Frosted Light + Slate Accent

    public int uiThemeMode = THEME_DEFAULT;
    public int uiTransparency = 86;      // 35..100% panel opacity
    public boolean uiBackgroundBlur = true;
    public int uiBlurRadius = 8;         // 2..16
    public int uiAccentRgb = 0x2DD4BF;   // Signature Slate Teal
    public int menuKeyCode = 54;         // LWJGL KEY_RSHIFT
    public boolean rememberMenuPos = true;

    // Global HUD Subtle Panel & Glow Defaults
    public boolean universalHudGlow = true;
    public int universalHudGlowStrength = 2;  // 1..5
    public int universalHudGlowOpacity = 45;  // 0..100%
    public int universalHudGlowRgb = 0xFFFFFF;
    public boolean universalHudSubtleBg = true;
    public int universalHudBgRgb = 0xFFFFFF;
    public int universalHudBgOpacity = 14;    // Subtle translucent white panel

    private static final SlateClient INSTANCE = new SlateClient();
    private final List<Module> modules = new ArrayList<Module>();
    private boolean initialized = false;

    public static SlateClient get() {
        return INSTANCE;
    }

    public void init() {
        if (initialized) return;
        initialized = true;
    }

    public void registerModule(Module module) {
        if (module == null) return;
        for (int i = 0; i < modules.size(); i++) {
            if (modules.get(i).id.equalsIgnoreCase(module.id)) return;
        }
        modules.add(module);
    }

    public List<Module> getModules() {
        return Collections.unmodifiableList(modules);
    }

    public List<Module> getModulesByCategory(Category category) {
        List<Module> out = new ArrayList<Module>();
        for (int i = 0; i < modules.size(); i++) {
            if (modules.get(i).category == category) out.add(modules.get(i));
        }
        return out;
    }

    public Module getModule(String id) {
        if (id == null) return null;
        for (int i = 0; i < modules.size(); i++) {
            if (modules.get(i).id.equalsIgnoreCase(id)) return modules.get(i);
        }
        return null;
    }

    public List<Module> searchModules(String rawQuery) {
        String q = (rawQuery == null) ? "" : rawQuery.trim().toLowerCase();
        List<Module> out = new ArrayList<Module>();
        for (int i = 0; i < modules.size(); i++) {
            if (modules.get(i).matchesSearch(q)) out.add(modules.get(i));
        }
        return out;
    }

    public void onClientTick(Minecraft client) {
        if (client == null) return;
        for (int i = 0; i < modules.size(); i++) {
            Module m = modules.get(i);
            if (m.isEnabled()) {
                try { m.onClientTick(client); } catch (Throwable ignored) {}
            }
        }
    }

    public void onRender2D(Minecraft client, int screenW, int screenH, float tickDelta) {
        if (client == null) return;
        for (int i = 0; i < modules.size(); i++) {
            Module m = modules.get(i);
            if (m.isEnabled() || (m.getPreviewSetting() != null && m.getPreviewSetting().get())) {
                try { m.onRender2D(client, screenW, screenH, tickDelta); } catch (Throwable ignored) {}
            }
        }
    }

    public void onRender3D(Minecraft client, float tickDelta, double camX, double camY, double camZ) {
        if (client == null) return;
        for (int i = 0; i < modules.size(); i++) {
            Module m = modules.get(i);
            if (m.isEnabled() || (m.getPreviewSetting() != null && m.getPreviewSetting().get())) {
                try { m.onRender3D(client, tickDelta, camX, camY, camZ); } catch (Throwable ignored) {}
            }
        }
    }

    public void onChatMessage(String rawFormatted, String cleanText) {
        for (int i = 0; i < modules.size(); i++) {
            Module m = modules.get(i);
            if (m.isEnabled()) {
                try { m.onChatMessage(rawFormatted, cleanText); } catch (Throwable ignored) {}
            }
        }
    }
}
