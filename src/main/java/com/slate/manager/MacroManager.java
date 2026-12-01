package com.slate.manager;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MacroManager {
    private static final MacroManager INSTANCE = new MacroManager();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public interface ChatSender {
        void send(Minecraft client, String text);
    }

    public static class MacroEntry {
        public String label;
        public String message; // e.g. "/ping", "/play bedwars_eight_one", or "gg"
        public int keyCode;    // LWJGL key (>0) or mouse (<0), 0 = unbound
        public boolean enabled = true;
        public long lastFiredMs = 0L;

        public MacroEntry(String label, String message, int keyCode, boolean enabled) {
            this.label = label;
            this.message = message;
            this.keyCode = keyCode;
            this.enabled = enabled;
        }
    }

    private final File macroFile;
    private final List<MacroEntry> macros = new ArrayList<MacroEntry>();
    private ChatSender directSender = null;
    private boolean reflectSearched = false;
    private Method reflectSendChatMethod = null;

    private MacroManager() {
        File dir = FabricLoader.getInstance().getConfigDir().resolve("slate").toFile();
        this.macroFile = new File(dir, "macros.json");
    }

    public static MacroManager get() {
        return INSTANCE;
    }

    public void setDirectChatSender(ChatSender sender) {
        this.directSender = sender;
    }

    public void init() {
        load();
        if (macros.isEmpty()) {
            macros.add(new MacroEntry("Ping Check", "/ping", 0, true));
            macros.add(new MacroEntry("Quick GG", "gg", 0, true));
            save();
        }
    }

    public List<MacroEntry> getMacros() {
        return Collections.unmodifiableList(macros);
    }

    public void addMacro(String label, String message, int keyCode) {
        if (message == null || message.trim().isEmpty()) return;
        String cleanLabel = (label == null || label.trim().isEmpty()) ? message.trim() : label.trim();
        macros.add(new MacroEntry(cleanLabel, message.trim(), keyCode, true));
        save();
    }

    public void removeMacro(int index) {
        if (index < 0 || index >= macros.size()) return;
        macros.remove(index);
        save();
    }

    public void execute(Minecraft client, MacroEntry macro) {
        if (client == null || client.player == null || macro == null || !macro.enabled) return;
        if (macro.message == null || macro.message.trim().isEmpty()) return;

        long now = System.currentTimeMillis();
        if (now - macro.lastFiredMs < 450L) return; // Anti-spam cooldown
        macro.lastFiredMs = now;

        if (directSender != null) {
            directSender.send(client, macro.message);
            return;
        }
        sendViaReflection(client.player, macro.message);
    }

    private void sendViaReflection(Object player, String msg) {
        if (player == null) return;
        if (!reflectSearched) {
            reflectSearched = true;
            Method fallback = null;
            for (Method m : player.getClass().getMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 1 && p[0] == String.class && m.getReturnType() == void.class) {
                    String n = m.getName().toLowerCase();
                    if (n.contains("chat") || n.equals("sendchatmessage")) {
                        reflectSendChatMethod = m;
                        break;
                    }
                    if (fallback == null && !n.contains("brand") && !n.contains("tag")) {
                        fallback = m;
                    }
                }
            }
            if (reflectSendChatMethod == null) reflectSendChatMethod = fallback;
        }
        if (reflectSendChatMethod != null) {
            try { reflectSendChatMethod.invoke(player, msg); } catch (Throwable ignored) {}
        }
    }

    public void save() {
        File parent = macroFile.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();

        JsonObject root = new JsonObject();
        JsonArray arr = new JsonArray();
        for (int i = 0; i < macros.size(); i++) {
            MacroEntry m = macros.get(i);
            JsonObject o = new JsonObject();
            o.addProperty("label", m.label);
            o.addProperty("message", m.message);
            o.addProperty("key", m.keyCode);
            o.addProperty("enabled", m.enabled);
            arr.add(o);
        }
        root.add("macros", arr);

        try (Writer w = new OutputStreamWriter(new FileOutputStream(macroFile), StandardCharsets.UTF_8)) {
            GSON.toJson(root, w);
        } catch (Throwable ignored) {}
    }

    public void load() {
        macros.clear();
        if (!macroFile.exists()) return;
        try (Reader r = new InputStreamReader(new FileInputStream(macroFile), StandardCharsets.UTF_8)) {
            JsonObject root = GSON.fromJson(r, JsonObject.class);
            if (root == null || !root.has("macros") || !root.get("macros").isJsonArray()) return;
            JsonArray arr = root.getAsJsonArray("macros");
            for (int i = 0; i < arr.size(); i++) {
                JsonElement el = arr.get(i);
                if (!el.isJsonObject()) continue;
                JsonObject o = el.getAsJsonObject();
                String label = o.has("label") ? o.get("label").getAsString() : "Macro";
                String msg = o.has("message") ? o.get("message").getAsString() : "";
                int key = o.has("key") ? o.get("key").getAsInt() : 0;
                boolean en = !o.has("enabled") || o.get("enabled").getAsBoolean();
                if (!msg.isEmpty()) {
                    macros.add(new MacroEntry(label, msg, key, en));
                }
            }
        } catch (Throwable ignored) {}
    }
}
