package com.slate.core;

import com.slate.manager.MacroManager;
import com.slate.manager.ProfileManager;
import net.minecraft.client.Minecraft;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SlateInput {
    private static final Map<Integer, Boolean> PREV_DOWN = new HashMap<Integer, Boolean>();
    private static Runnable menuOpenAction = null;

    public static void setMenuOpenAction(Runnable action) {
        menuOpenAction = action;
    }

    // Convention: code > 0 => LWJGL Keyboard key; code < 0 => Mouse button ((-code) - 1)
    public static int encodeMouseButton(int mouseButton) {
        return -(mouseButton + 1);
    }

    public static boolean isBindDown(int code) {
        if (code == 0) return false;
        try {
            if (code > 0) return Keyboard.isKeyDown(code);
            return Mouse.isButtonDown((-code) - 1);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isJustPressed(int code) {
        if (code == 0) return false;
        boolean down = isBindDown(code);
        Boolean prev = PREV_DOWN.get(Integer.valueOf(code));
        boolean wasDown = (prev != null && prev.booleanValue());
        PREV_DOWN.put(Integer.valueOf(code), Boolean.valueOf(down));
        return down && !wasDown;
    }

    public static String getBindName(int code) {
        if (code == 0) return "None";
        if (code < 0) {
            int btn = (-code) - 1;
            if (btn == 0) return "LMB";
            if (btn == 1) return "RMB";
            if (btn == 2) return "MMB";
            return "M" + (btn + 1);
        }
        try {
            String n = Keyboard.getKeyName(code);
            return (n == null || n.isEmpty()) ? ("KEY_" + code) : n;
        } catch (Throwable ignored) {
            return "KEY_" + code;
        }
    }

    public static void pollClientHotkeys(Minecraft client) {
        if (client == null || client.player == null) return;
        if (client.screen != null) return; // Don't fire gameplay hotkeys while typing in menus/chat

        SlateClient slate = SlateClient.get();

        // 1. Open Slate.gg Menu
        if (isJustPressed(slate.menuKeyCode) && menuOpenAction != null) {
            menuOpenAction.run();
            return;
        }

        // 2. Module Toggle Hotkeys
        List<Module> modules = slate.getModules();
        for (int i = 0; i < modules.size(); i++) {
            Module m = modules.get(i);
            if (m.getKeyCode() != 0 && isJustPressed(m.getKeyCode())) {
                m.toggle();
                ProfileManager.get().saveActiveProfile();
            }
        }

        // 3. Profile Switcher Hotkeys
        List<ProfileManager.ProfileMeta> profiles = ProfileManager.get().getProfiles();
        for (int i = 0; i < profiles.size(); i++) {
            ProfileManager.ProfileMeta pm = profiles.get(i);
            if (pm.keyCode != 0 && isJustPressed(pm.keyCode)) {
                ProfileManager.get().loadProfile(pm.name);
            }
        }

        // 4. Command / Chat Macro Hotkeys
        List<MacroManager.MacroEntry> macros = MacroManager.get().getMacros();
        for (int i = 0; i < macros.size(); i++) {
            MacroManager.MacroEntry macro = macros.get(i);
            if (macro.enabled && macro.keyCode != 0 && isJustPressed(macro.keyCode)) {
                MacroManager.get().execute(client, macro);
            }
        }
    }
}
