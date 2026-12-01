package com.slate.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.awt.Color;

public abstract class Setting {
    public final String id;
    public final String name;
    public final String description;
    public final String group; // "General", "Visual", "Render", "Animation", "HUD", "Advanced"
    public boolean isPreviewOption = false;

    protected Setting(String id, String name, String description, String group) {
        this.id = id;
        this.name = name;
        this.description = (description == null) ? "" : description;
        this.group = (group == null || group.isEmpty()) ? "General" : group;
    }

    public Setting markPreview() {
        this.isPreviewOption = true;
        return this;
    }

    public boolean matchesQuery(String queryLower) {
        if (queryLower == null || queryLower.isEmpty()) return true;
        if ("preview".equals(queryLower) || "previews".equals(queryLower)) {
            return isPreviewOption || name.toLowerCase().contains("preview");
        }
        return name.toLowerCase().contains(queryLower)
                || description.toLowerCase().contains(queryLower)
                || group.toLowerCase().contains(queryLower)
                || (isPreviewOption && "preview".contains(queryLower));
    }

    public abstract void reset();
    public abstract JsonElement toJson();
    public abstract void fromJson(JsonElement el);

    // ---------- 1. Boolean Toggle ----------
    public static class BoolSetting extends Setting {
        public final boolean defaultValue;
        private boolean value;
        public float animProgress;

        public BoolSetting(String id, String name, String desc, String group, boolean defaultValue) {
            super(id, name, desc, group);
            this.defaultValue = defaultValue;
            this.value = defaultValue;
            this.animProgress = defaultValue ? 1.0F : 0.0F;
        }

        public boolean get() { return value; }
        public void set(boolean v) { this.value = v; }
        public void toggle() { this.value = !this.value; }

        @Override public void reset() { this.value = defaultValue; }
        @Override public JsonElement toJson() { return new JsonPrimitive(value); }
        @Override public void fromJson(JsonElement el) {
            if (el != null && el.isJsonPrimitive()) this.value = el.getAsBoolean();
        }
    }

    // ---------- 2. Numeric Slider (int / float / range / opacity / thickness) ----------
    public static class NumberSetting extends Setting {
        public final double min;
        public final double max;
        public final double step;
        public final double defaultValue;
        public final String unit;
        private double value;

        public NumberSetting(String id, String name, String desc, String group,
                             double min, double max, double defaultValue, double step, String unit) {
            super(id, name, desc, group);
            this.min = min;
            this.max = max;
            this.step = (step <= 0.0D) ? 1.0D : step;
            this.defaultValue = clamp(defaultValue);
            this.value = this.defaultValue;
            this.unit = (unit == null) ? "" : unit;
        }

        public double get() { return value; }
        public int getInt() { return (int) Math.round(value); }
        public float getFloat() { return (float) value; }

        public void set(double v) {
            double clamped = clamp(v);
            double snapped = Math.round((clamped - min) / step) * step + min;
            this.value = clamp(snapped);
        }

        public double getNormalized() {
            return (max <= min) ? 0.0D : (value - min) / (max - min);
        }

        public String formatValue() {
            if (step >= 1.0D) return getInt() + unit;
            if (step >= 0.1D) return String.format("%.1f%s", value, unit);
            return String.format("%.2f%s", value, unit);
        }

        private double clamp(double v) {
            return v < min ? min : (v > max ? max : v);
        }

        @Override public void reset() { this.value = defaultValue; }
        @Override public JsonElement toJson() { return new JsonPrimitive(value); }
        @Override public void fromJson(JsonElement el) {
            if (el != null && el.isJsonPrimitive()) set(el.getAsDouble());
        }
    }

    // ---------- 3. Mode Dropdown / Cycler ----------
    public static class ModeSetting extends Setting {
        public final String[] modes;
        public final int defaultIndex;
        private int index;

        public ModeSetting(String id, String name, String desc, String group, int defaultIndex, String... modes) {
            super(id, name, desc, group);
            this.modes = (modes == null || modes.length == 0) ? new String[]{"Default"} : modes;
            this.defaultIndex = Math.max(0, Math.min(defaultIndex, this.modes.length - 1));
            this.index = this.defaultIndex;
        }

        public int getIndex() { return index; }
        public String getMode() { return modes[index]; }

        public void setIndex(int idx) {
            if (modes.length == 0) return;
            this.index = ((idx % modes.length) + modes.length) % modes.length;
        }

        public void cycle() { setIndex(index + 1); }

        @Override public void reset() { this.index = defaultIndex; }
        @Override public JsonElement toJson() { return new JsonPrimitive(index); }
        @Override public void fromJson(JsonElement el) {
            if (el != null && el.isJsonPrimitive()) setIndex(el.getAsInt());
        }
    }

    // ---------- 4. Unified Color + Opacity + Chroma + Speed ----------
    public static class ColorSetting extends Setting {
        public final int defaultRgb;
        public final int defaultOpacity;
        public final boolean defaultChroma;

        private int rgb;
        private int opacity; // 0..100
        private boolean chroma;
        private float chromaSpeed; // 0.25x..3.0x

        public ColorSetting(String id, String name, String desc, String group,
                            int defaultRgb, int defaultOpacity, boolean defaultChroma) {
            super(id, name, desc, group);
            this.defaultRgb = defaultRgb & 0xFFFFFF;
            this.defaultOpacity = Math.max(0, Math.min(100, defaultOpacity));
            this.defaultChroma = defaultChroma;
            reset();
        }

        public int getRawRgb() { return rgb; }
        public void setRgb(int rgb) { this.rgb = rgb & 0xFFFFFF; }
        public int getOpacity() { return opacity; }
        public void setOpacity(int op) { this.opacity = Math.max(0, Math.min(100, op)); }
        public float getAlphaFloat() { return opacity / 100.0F; }
        public boolean isChroma() { return chroma; }
        public void setChroma(boolean c) { this.chroma = c; }
        public float getChromaSpeed() { return chromaSpeed; }
        public void setChromaSpeed(float s) { this.chromaSpeed = Math.max(0.25F, Math.min(3.0F, s)); }

        public int resolveRgb(float phaseOffset) {
            if (!chroma) return rgb;
            double cycleMs = 4000.0D / Math.max(0.25F, chromaSpeed);
            float base = (float) ((System.currentTimeMillis() % (long) cycleMs) / cycleMs);
            float hue = (base + phaseOffset) - (float) Math.floor(base + phaseOffset);
            return Color.HSBtoRGB(hue, 0.78F, 1.0F) & 0xFFFFFF;
        }

        public int resolveArgb(float phaseOffset) {
            int a = Math.round((opacity / 100.0F) * 255.0F) & 0xFF;
            return (a << 24) | resolveRgb(phaseOffset);
        }

        @Override public void reset() {
            this.rgb = defaultRgb;
            this.opacity = defaultOpacity;
            this.chroma = defaultChroma;
            this.chromaSpeed = 1.0F;
        }

        @Override public JsonElement toJson() {
            JsonObject o = new JsonObject();
            o.addProperty("rgb", rgb);
            o.addProperty("opacity", opacity);
            o.addProperty("chroma", chroma);
            o.addProperty("speed", chromaSpeed);
            return o;
        }

        @Override public void fromJson(JsonElement el) {
            if (el == null || !el.isJsonObject()) return;
            JsonObject o = el.getAsJsonObject();
            if (o.has("rgb")) setRgb(o.get("rgb").getAsInt());
            if (o.has("opacity")) setOpacity(o.get("opacity").getAsInt());
            if (o.has("chroma")) setChroma(o.get("chroma").getAsBoolean());
            if (o.has("speed")) setChromaSpeed(o.get("speed").getAsFloat());
        }
    }

    // ---------- 5. Keybind Setting (Keyboard > 0, Mouse < 0, 0 = Unbound) ----------
    public static class KeybindSetting extends Setting {
        public final int defaultKey;
        private int keyCode;

        public KeybindSetting(String id, String name, String desc, String group, int defaultKey) {
            super(id, name, desc, group);
            this.defaultKey = defaultKey;
            this.keyCode = defaultKey;
        }

        public int getKeyCode() { return keyCode; }
        public void setKeyCode(int keyCode) { this.keyCode = keyCode; }

        @Override public void reset() { this.keyCode = defaultKey; }
        @Override public JsonElement toJson() { return new JsonPrimitive(keyCode); }
        @Override public void fromJson(JsonElement el) {
            if (el != null && el.isJsonPrimitive()) this.keyCode = el.getAsInt();
        }
    }

    // ---------- 6. Free Text Setting (Allows Empty String During Editing!) ----------
    public static class TextSetting extends Setting {
        public final String defaultValue;
        public final int maxLength;
        private String value;

        public TextSetting(String id, String name, String desc, String group, String defaultValue, int maxLength) {
            super(id, name, desc, group);
            this.defaultValue = (defaultValue == null) ? "" : defaultValue;
            this.maxLength = Math.max(1, maxLength);
            this.value = this.defaultValue;
        }

        public String get() { return value; }

        public String getOrDefault() {
            return (value == null || value.trim().isEmpty()) ? defaultValue : value;
        }

        public void set(String v) {
            if (v == null) v = "";
            if (v.length() > maxLength) v = v.substring(0, maxLength);
            this.value = v;
        }

        @Override public void reset() { this.value = defaultValue; }
        @Override public JsonElement toJson() { return new JsonPrimitive(value); }
        @Override public void fromJson(JsonElement el) {
            if (el != null && el.isJsonPrimitive()) set(el.getAsString());
        }
    }
}
