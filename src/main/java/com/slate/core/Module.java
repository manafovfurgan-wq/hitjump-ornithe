package com.slate.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

public abstract class Module {
    public final String id;
    public final String name;
    public final Category category;
    public final String shortInfo;    // Shown on hover over module name
    public final String detailedInfo; // Shown when clicking the "i" button

    private boolean enabled;
    private int keyCode; // 0 = none
    private boolean favorite;
    public boolean expandedInGui;
    public float toggleAnim;
    public float hoverAnim;

    protected final List<Setting> settings = new ArrayList<Setting>();
    protected Setting.BoolSetting previewSetting = null;

    protected Module(String id, String name, Category category, String shortInfo, String detailedInfo) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.shortInfo = (shortInfo == null) ? "" : shortInfo;
        this.detailedInfo = (detailedInfo == null || detailedInfo.isEmpty()) ? this.shortInfo : detailedInfo;
    }

    protected <T extends Setting> T register(T setting) {
        this.settings.add(setting);
        return setting;
    }

    protected Setting.BoolSetting addPreviewSetting(String desc) {
        Setting.BoolSetting s = new Setting.BoolSetting(
                "preview", "Live Preview", desc, "General", false
        );
        s.markPreview();
        this.previewSetting = s;
        return register(s);
    }

    public boolean hasPreviewOption() {
        if (previewSetting != null) return true;
        for (int i = 0; i < settings.size(); i++) {
            if (settings.get(i).isPreviewOption) return true;
        }
        return false;
    }

    public Setting.BoolSetting getPreviewSetting() {
        return previewSetting;
    }

    public List<Setting> getSettings() {
        return settings;
    }

    public boolean isEnabled() { return enabled; }

    public void setEnabled(boolean state) {
        if (this.enabled == state) return;
        this.enabled = state;
        if (state) onEnable();
        else onDisable();
    }

    public void toggle() { setEnabled(!enabled); }

    public int getKeyCode() { return keyCode; }
    public void setKeyCode(int keyCode) { this.keyCode = keyCode; }

    public boolean isFavorite() { return favorite; }
    public void setFavorite(boolean favorite) { this.favorite = favorite; }

    public String getHudSuffix() { return ""; }

    public void onEnable() {}
    public void onDisable() {}
    public void onClientTick(Minecraft client) {}
    public void onRender2D(Minecraft client, int screenW, int screenH, float tickDelta) {}
    public void onRender3D(Minecraft client, float tickDelta, double camX, double camY, double camZ) {}
    public void onChatMessage(String rawFormatted, String cleanText) {}

    public boolean matchesSearch(String queryLower) {
        if (queryLower == null || queryLower.isEmpty()) return true;
        if ("preview".equals(queryLower) || "previews".equals(queryLower)) {
            return hasPreviewOption();
        }
        if (name.toLowerCase().contains(queryLower)
                || shortInfo.toLowerCase().contains(queryLower)
                || category.displayName.toLowerCase().contains(queryLower)) {
            return true;
        }
        for (int i = 0; i < settings.size(); i++) {
            if (settings.get(i).matchesQuery(queryLower)) return true;
        }
        return false;
    }

    public void resetSettings() {
        for (int i = 0; i < settings.size(); i++) {
            settings.get(i).reset();
        }
    }

    public JsonObject toJson(boolean includeEnabledState) {
        JsonObject obj = new JsonObject();
        if (includeEnabledState) {
            obj.addProperty("enabled", enabled);
        }
        obj.addProperty("key", keyCode);
        obj.addProperty("favorite", favorite);
        JsonObject sObj = new JsonObject();
        for (int i = 0; i < settings.size(); i++) {
            Setting s = settings.get(i);
            sObj.add(s.id, s.toJson());
        }
        obj.add("settings", sObj);
        return obj;
    }

    public void fromJson(JsonObject obj, boolean loadEnabledState) {
        if (obj == null) return;
        if (loadEnabledState && obj.has("enabled")) {
            setEnabled(obj.get("enabled").getAsBoolean());
        }
        if (obj.has("key")) this.keyCode = obj.get("key").getAsInt();
        if (obj.has("favorite")) this.favorite = obj.get("favorite").getAsBoolean();
        if (obj.has("settings") && obj.get("settings").isJsonObject()) {
            JsonObject sObj = obj.getAsJsonObject("settings");
            for (int i = 0; i < settings.size(); i++) {
                Setting s = settings.get(i);
                JsonElement el = sObj.get(s.id);
                if (el != null) s.fromJson(el);
            }
        }
    }
}
