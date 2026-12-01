package com.slate.module.movement;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlateHooks;
import com.slate.core.SlatePlayerUtil;
import com.slate.ui.SlateClickGuiScreen;
import net.minecraft.client.Minecraft;
import org.lwjgl.input.Keyboard;

public class InvWalkModule extends Module {
    public final Setting.BoolSetting allowJump = register(new Setting.BoolSetting(
            "jump", "Allow Jump", "Lets you press Space to jump while inside inventories or menus.",
            "General", true
    ));
    public final Setting.BoolSetting allowSprint = register(new Setting.BoolSetting(
            "sprint", "Allow Sprint", "Lets you sprint while walking inside inventories.",
            "General", true
    ));
    public final Setting.BoolSetting arrowKeysLook = register(new Setting.BoolSetting(
            "arrow_look", "Arrow Keys Rotate", "Use Up/Down/Left/Right arrow keys to look around while in your inventory.",
            "General", true
    ));
    public final Setting.NumberSetting arrowTurnSpeed = register(new Setting.NumberSetting(
            "turn_speed", "Arrow Turn Speed", "Camera turn speed when using Arrow keys in inventory.",
            "General", 1.0D, 8.0D, 3.5D, 0.5D, ""
    ));

    private boolean wasDrivingKeys = false;

    public InvWalkModule() {
        super(
                "inv_walk",
                "InvWalk",
                Category.MOVEMENT,
                "Keep moving (WASD, Space, Sprint) while your inventory, chests, or Slate.gg GUI are open.",
                "ON: Forwards your physical WASD, Jump, and Sprint keys to Minecraft while container screens or the Slate.gg ClickGUI are open.\n" +
                "Safety: Automatically pauses whenever Chat, Signs, Command Blocks, Books, Anvils, or Slate.gg text search boxes are focused so you never walk while typing."
        );
    }

    @Override
    public void onClientTick(Minecraft client) {
        if (client == null || client.player == null) return;
        SlateHooks.invWalkActive = true;

        if (client.screen == null) {
            if (wasDrivingKeys) {
                syncAllToPhysical(client);
                wasDrivingKeys = false;
            }
            return;
        }

        if (isTypingScreen(client.screen)) {
            if (wasDrivingKeys) {
                releaseMovementKeys(client);
                wasDrivingKeys = false;
            }
            return;
        }

        wasDrivingKeys = true;
        SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_FORWARD, SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_FORWARD));
        SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_BACK, SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_BACK));
        SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_LEFT, SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_LEFT));
        SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_RIGHT, SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_RIGHT));

        if (allowJump.get()) {
            SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_JUMP, SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_JUMP));
        }
        if (allowSprint.get()) {
            SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_SPRINT, SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_SPRINT));
        }

        if (arrowKeysLook.get()) {
            float spd = arrowTurnSpeed.getFloat();
            float yaw = SlatePlayerUtil.getYaw(client.player);
            float pitch = SlatePlayerUtil.getPitch(client.player);
            boolean changed = false;
            if (Keyboard.isKeyDown(Keyboard.KEY_LEFT))  { yaw -= spd; changed = true; }
            if (Keyboard.isKeyDown(Keyboard.KEY_RIGHT)) { yaw += spd; changed = true; }
            if (Keyboard.isKeyDown(Keyboard.KEY_UP))    { pitch -= spd * 0.75F; changed = true; }
            if (Keyboard.isKeyDown(Keyboard.KEY_DOWN))  { pitch += spd * 0.75F; changed = true; }
            if (changed) {
                SlatePlayerUtil.setRotation(client.player, yaw, pitch);
            }
        }
    }

    @Override
    public void onDisable() {
        SlateHooks.invWalkActive = false;
        wasDrivingKeys = false;
        Minecraft client = com.slate.core.SlateRenderBridge.cachedClient;
        if (client != null && client.screen == null) {
            syncAllToPhysical(client);
        }
    }

    private static boolean isTypingScreen(Object screen) {
        if (screen instanceof SlateClickGuiScreen) {
            return SlateClickGuiScreen.isTextFocused();
        }
        String n = screen.getClass().getSimpleName().toLowerCase();
        return n.contains("chat") || n.contains("sign") || n.contains("book")
                || n.contains("command") || n.contains("anvil") || n.contains("rename")
                || n.contains("server") || n.contains("world") || n.contains("control");
    }

    private static void syncAllToPhysical(Minecraft client) {
        SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_FORWARD, SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_FORWARD));
        SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_BACK, SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_BACK));
        SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_LEFT, SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_LEFT));
        SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_RIGHT, SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_RIGHT));
        SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_JUMP, SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_JUMP));
        SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_SPRINT, SlatePlayerUtil.isPhysicalKeyDown(client, SlatePlayerUtil.DEF_SPRINT));
    }

    private static void releaseMovementKeys(Minecraft client) {
        SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_FORWARD, false);
        SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_BACK, false);
        SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_LEFT, false);
        SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_RIGHT, false);
        SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_JUMP, false);
        SlatePlayerUtil.setKeyPressed(client, SlatePlayerUtil.DEF_SPRINT, false);
    }
}
