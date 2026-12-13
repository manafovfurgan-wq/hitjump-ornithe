package com.slate.core;

import com.google.gson.JsonElement;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public abstract class Module {
    public final String id;
    public final String name;
    public final Category category;
    public final String detailedDocs;

    private boolean enabled = false;
    private boolean favorite = false;
    private boolean legitMode = false;
    private int keyCode = 0;
    private final List<Setting> settings = new ArrayList<Setting>();
    private final Map<String, JsonElement> customBackup = new HashMap<String, JsonElement>();

    // UI animation state
    public float toggleAnim = 0.0F;
    public float expandAnim = 0.0F;
    public boolean expanded = false;

    protected Module(String id, String name, Category category, String detailedDocs) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.detailedDocs = (detailedDocs == null) ? "" : detailedDocs;
    }

    protected <T extends Setting> T register(T setting) {
        settings.add(setting);
        return setting;
    }

    protected Setting.BoolSetting addPreviewSetting(String description) {
        return register(new Setting.BoolSetting("preview", "Live Preview", description, false));
    }

    public List<Setting> getSettings() {
        return Collections.unmodifiableList(settings);
    }

    public Setting getSettingById(String settingId) {
        for (int i = 0; i < settings.size(); i++) {
            if (settings.get(i).id.equals(settingId)) return settings.get(i);
        }
        return null;
    }

    /**
     * Value to write into a saved profile. While Legit mode is active the live settings hold the preset,
     * so the user's own (backed-up) values are saved instead and survive a restart.
     */
    public JsonElement getSettingJsonForSave(Setting s) {
        if (legitMode) {
            JsonElement backup = customBackup.get(s.id);
            if (backup != null) return backup;
        }
        return s.toJson();
    }

    public boolean isEnabled() { return enabled; }

    public void setEnabled(boolean state) {
        if (this.enabled == state) return;
        this.enabled = state;
        if (state) onEnable();
        else onDisable();
    }

    public void toggle() { setEnabled(!enabled); }

    public boolean isFavorite() { return favorite; }
    public void setFavorite(boolean favorite) { this.favorite = favorite; }
    public void toggleFavorite() { this.favorite = !this.favorite; }

    /**
     * Override to return true and implement applyLegitPreset() for Hypixel/Minemen-safe 1-click tuning.
     */
    public boolean hasLegitPreset() { return false; }
    protected void applyLegitPreset() {}

    public boolean isLegitMode() { return legitMode; }

    public void setLegitMode(boolean state) {
        if (!hasLegitPreset() || this.legitMode == state) return;
        if (state) {
            customBackup.clear();
            for (int i = 0; i < settings.size(); i++) {
                Setting s = settings.get(i);
                customBackup.put(s.id, s.toJson());
            }
            this.legitMode = true;
            applyLegitPreset();
        } else {
            this.legitMode = false;
            for (int i = 0; i < settings.size(); i++) {
                Setting s = settings.get(i);
                if (customBackup.containsKey(s.id)) {
                    s.fromJson(customBackup.get(s.id));
                }
            }
        }
    }

    public void toggleLegitMode() { setLegitMode(!legitMode); }

    public int getKeyCode() { return keyCode; }
    public void setKeyCode(int keyCode) { this.keyCode = keyCode; }

    public void resetSettings() {
        this.legitMode = false;
        this.customBackup.clear();
        for (int i = 0; i < settings.size(); i++) {
            settings.get(i).reset();
        }
    }

    public String getHudSuffix() { return ""; }

    public void onEnable() {}
    public void onDisable() {}
    public void onClientTick(Minecraft mc) {}
    public void onRender2D(Minecraft mc, int screenW, int screenH, float partialTicks) {}
    public void onRender3D(Minecraft mc, float partialTicks) {}
    public void onChatMessage(String formatted, String unformatted) {}
}
