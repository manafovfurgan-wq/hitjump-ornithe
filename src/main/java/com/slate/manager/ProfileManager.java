package com.slate.manager;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slate.core.Module;
import com.slate.core.SlateClient;
import net.fabricmc.loader.api.FabricLoader;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ProfileManager {
    private static final ProfileManager INSTANCE = new ProfileManager();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final File rootDir;
    private final File profilesDir;
    private final File indexFile;

    public static class ProfileMeta {
        public String name;
        public int keyCode; // 0 = unbound
        public boolean loadModuleStates = true;

        public ProfileMeta(String name, int keyCode, boolean loadModuleStates) {
            this.name = name;
            this.keyCode = keyCode;
            this.loadModuleStates = loadModuleStates;
        }
    }

    private final List<ProfileMeta> profiles = new ArrayList<ProfileMeta>();
    private String activeProfileName = "Default";
    private String lastNotification = "";
    private long lastNotificationMs = 0L;

    // Shared layout maps saved per profile (Window ID -> [x, y, openFlag], HUD ID -> [x, y, scalePct])
    public final Map<String, int[]> windowLayouts = new HashMap<String, int[]>();
    public final Map<String, int[]> hudLayouts = new HashMap<String, int[]>();

    private ProfileManager() {
        this.rootDir = FabricLoader.getInstance().getConfigDir().resolve("slate").toFile();
        this.profilesDir = new File(this.rootDir, "profiles");
        this.indexFile = new File(this.rootDir, "profiles_index.json");
    }

    public static ProfileManager get() {
        return INSTANCE;
    }

    public void init() {
        ensureDirs();
        loadIndex();
        if (profiles.isEmpty()) {
            profiles.add(new ProfileMeta("Default", 0, true));
            activeProfileName = "Default";
            saveActiveProfile();
            saveIndex();
        } else {
            loadProfile(activeProfileName);
        }
    }

    public List<ProfileMeta> getProfiles() {
        return Collections.unmodifiableList(profiles);
    }

    public String getActiveProfileName() {
        return activeProfileName;
    }

    public String getActiveNotification() {
        if (lastNotification.isEmpty() || System.currentTimeMillis() - lastNotificationMs > 2800L) {
            return "";
        }
        return lastNotification;
    }

    public ProfileMeta getMeta(String name) {
        if (name == null) return null;
        for (int i = 0; i < profiles.size(); i++) {
            if (profiles.get(i).name.equalsIgnoreCase(name)) return profiles.get(i);
        }
        return null;
    }

    public boolean createProfile(String rawName) {
        String clean = sanitizeName(rawName);
        if (clean.isEmpty() || getMeta(clean) != null) return false;
        profiles.add(new ProfileMeta(clean, 0, true));
        activeProfileName = clean;
        saveActiveProfile();
        saveIndex();
        notifyUser("Created profile: " + clean);
        return true;
    }

    public boolean deleteProfile(String name) {
        if (profiles.size() <= 1) return false;
        ProfileMeta meta = getMeta(name);
        if (meta == null) return false;

        profiles.remove(meta);
        File f = fileForProfile(meta.name);
        if (f.exists()) f.delete();

        if (activeProfileName.equalsIgnoreCase(meta.name)) {
            activeProfileName = profiles.get(0).name;
            loadProfile(activeProfileName);
        }
        saveIndex();
        notifyUser("Deleted profile: " + meta.name);
        return true;
    }

    public void setProfileKeybind(String name, int keyCode) {
        ProfileMeta meta = getMeta(name);
        if (meta == null) return;
        meta.keyCode = keyCode;
        saveIndex();
    }

    public void saveActiveProfile() {
        ensureDirs();
        SlateClient client = SlateClient.get();
        JsonObject root = new JsonObject();
        root.addProperty("profileName", activeProfileName);

        // Global UI & HUD theme settings
        JsonObject ui = new JsonObject();
        ui.addProperty("theme", client.uiThemeMode);
        ui.addProperty("transparency", client.uiTransparency);
        ui.addProperty("blur", client.uiBackgroundBlur);
        ui.addProperty("blurRadius", client.uiBlurRadius);
        ui.addProperty("accent", client.uiAccentRgb);
        ui.addProperty("menuKey", client.menuKeyCode);
        ui.addProperty("rememberPos", client.rememberMenuPos);
        ui.addProperty("hudGlow", client.universalHudGlow);
        ui.addProperty("hudGlowStrength", client.universalHudGlowStrength);
        ui.addProperty("hudGlowOpacity", client.universalHudGlowOpacity);
        ui.addProperty("hudGlowRgb", client.universalHudGlowRgb);
        ui.addProperty("hudSubtleBg", client.universalHudSubtleBg);
        ui.addProperty("hudBgRgb", client.universalHudBgRgb);
        ui.addProperty("hudBgOpacity", client.universalHudBgOpacity);
        root.add("ui", ui);

        // Local Nicker state
        root.add("nicker", LocalNicker.get().toJson());

        // Window & HUD layouts
        root.add("windows", encodeIntArrayMap(windowLayouts));
        root.add("hud", encodeIntArrayMap(hudLayouts));

        // All Modules
        JsonObject mods = new JsonObject();
        List<Module> list = client.getModules();
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            mods.add(m.id, m.toJson(true));
        }
        root.add("modules", mods);

        writeJson(fileForProfile(activeProfileName), root);
        saveIndex();
    }

    public boolean loadProfile(String name) {
        ProfileMeta meta = getMeta(name);
        if (meta == null) return false;

        activeProfileName = meta.name;
        File f = fileForProfile(meta.name);
        JsonObject root = readJson(f);
        if (root == null) {
            saveActiveProfile();
            return true;
        }

        SlateClient client = SlateClient.get();
        if (root.has("ui") && root.get("ui").isJsonObject()) {
            JsonObject ui = root.getAsJsonObject("ui");
            if (ui.has("theme")) client.uiThemeMode = ui.get("theme").getAsInt();
            if (ui.has("transparency")) client.uiTransparency = ui.get("transparency").getAsInt();
            if (ui.has("blur")) client.uiBackgroundBlur = ui.get("blur").getAsBoolean();
            if (ui.has("blurRadius")) client.uiBlurRadius = ui.get("blurRadius").getAsInt();
            if (ui.has("accent")) client.uiAccentRgb = ui.get("accent").getAsInt();
            if (ui.has("menuKey")) client.menuKeyCode = ui.get("menuKey").getAsInt();
            if (ui.has("rememberPos")) client.rememberMenuPos = ui.get("rememberPos").getAsBoolean();
            if (ui.has("hudGlow")) client.universalHudGlow = ui.get("hudGlow").getAsBoolean();
            if (ui.has("hudGlowStrength")) client.universalHudGlowStrength = ui.get("hudGlowStrength").getAsInt();
            if (ui.has("hudGlowOpacity")) client.universalHudGlowOpacity = ui.get("hudGlowOpacity").getAsInt();
            if (ui.has("hudGlowRgb")) client.universalHudGlowRgb = ui.get("hudGlowRgb").getAsInt();
            if (ui.has("hudSubtleBg")) client.universalHudSubtleBg = ui.get("hudSubtleBg").getAsBoolean();
            if (ui.has("hudBgRgb")) client.universalHudBgRgb = ui.get("hudBgRgb").getAsInt();
            if (ui.has("hudBgOpacity")) client.universalHudBgOpacity = ui.get("hudBgOpacity").getAsInt();
        }

        if (root.has("nicker") && root.get("nicker").isJsonObject()) {
            LocalNicker.get().fromJson(root.getAsJsonObject("nicker"));
        }

        if (root.has("windows") && root.get("windows").isJsonObject()) {
            decodeIntArrayMap(root.getAsJsonObject("windows"), windowLayouts);
        }
        if (root.has("hud") && root.get("hud").isJsonObject()) {
            decodeIntArrayMap(root.getAsJsonObject("hud"), hudLayouts);
        }

        if (root.has("modules") && root.get("modules").isJsonObject()) {
            JsonObject mods = root.getAsJsonObject("modules");
            List<Module> list = client.getModules();
            for (int i = 0; i < list.size(); i++) {
                Module m = list.get(i);
                if (mods.has(m.id) && mods.get(m.id).isJsonObject()) {
                    m.fromJson(mods.getAsJsonObject(m.id), meta.loadModuleStates);
                }
            }
        }

        saveIndex();
        notifyUser("Switched profile: " + meta.name);
        return true;
    }

    private void loadIndex() {
        profiles.clear();
        JsonObject root = readJson(indexFile);
        if (root == null) return;
        if (root.has("active")) {
            activeProfileName = root.get("active").getAsString();
        }
        if (root.has("list") && root.get("list").isJsonArray()) {
            JsonArray arr = root.getAsJsonArray("list");
            for (int i = 0; i < arr.size(); i++) {
                JsonElement el = arr.get(i);
                if (!el.isJsonObject()) continue;
                JsonObject o = el.getAsJsonObject();
                String name = o.has("name") ? o.get("name").getAsString() : "";
                int key = o.has("key") ? o.get("key").getAsInt() : 0;
                boolean states = !o.has("loadStates") || o.get("loadStates").getAsBoolean();
                if (!name.isEmpty()) {
                    profiles.add(new ProfileMeta(name, key, states));
                }
            }
        }
    }

    private void saveIndex() {
        ensureDirs();
        JsonObject root = new JsonObject();
        root.addProperty("active", activeProfileName);
        JsonArray arr = new JsonArray();
        for (int i = 0; i < profiles.size(); i++) {
            ProfileMeta m = profiles.get(i);
            JsonObject o = new JsonObject();
            o.addProperty("name", m.name);
            o.addProperty("key", m.keyCode);
            o.addProperty("loadStates", m.loadModuleStates);
            arr.add(o);
        }
        root.add("list", arr);
        writeJson(indexFile, root);
    }

    private void notifyUser(String msg) {
        this.lastNotification = msg;
        this.lastNotificationMs = System.currentTimeMillis();
    }

    private void ensureDirs() {
        if (!rootDir.exists()) rootDir.mkdirs();
        if (!profilesDir.exists()) profilesDir.mkdirs();
    }

    private File fileForProfile(String name) {
        String safe = name.replaceAll("[^A-Za-z0-9_\\- ]", "").trim().replace(' ', '_');
        if (safe.isEmpty()) safe = "Default";
        return new File(profilesDir, safe + ".json");
    }

    private String sanitizeName(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("[^A-Za-z0-9_\\- ]", "").trim();
        return s.length() > 24 ? s.substring(0, 24) : s;
    }

    private static JsonObject encodeIntArrayMap(Map<String, int[]> map) {
        JsonObject out = new JsonObject();
        for (Map.Entry<String, int[]> e : map.entrySet()) {
            JsonArray arr = new JsonArray();
            int[] vals = e.getValue();
            if (vals != null) {
                for (int i = 0; i < vals.length; i++) arr.add(vals[i]);
            }
            out.add(e.getKey(), arr);
        }
        return out;
    }

    private static void decodeIntArrayMap(JsonObject obj, Map<String, int[]> target) {
        target.clear();
        for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
            if (!e.getValue().isJsonArray()) continue;
            JsonArray arr = e.getValue().getAsJsonArray();
            int[] vals = new int[arr.size()];
            for (int i = 0; i < arr.size(); i++) {
                vals[i] = arr.get(i).getAsInt();
            }
            target.put(e.getKey(), vals);
        }
    }

    private static JsonObject readJson(File file) {
        if (file == null || !file.exists()) return null;
        try (Reader r = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
            return GSON.fromJson(r, JsonObject.class);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void writeJson(File file, JsonObject obj) {
        try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            GSON.toJson(obj, w);
        } catch (Throwable ignored) {
        }
    }
}
