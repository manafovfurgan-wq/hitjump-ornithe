package com.slate.manager;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LocalNicker {
    private static final LocalNicker INSTANCE = new LocalNicker();
    private static final String[] RANDOM_POOL = {
            "SlateUser", "NullVector", "CalmBridge", "ZeroPing",
            "MutedBlade", "PixelDrift", "CrispFrame", "VelvetEdge"
    };

    private boolean enabled = false;
    private String fakeName = "SlateUser"; // Allowed to be "" while actively editing in GUI!
    private boolean wordBoundaryGuard = true;
    private boolean hideOtherPlayers = false;

    private String realName = "";
    private Pattern cachedPattern = null;
    private String cachedPatternSource = "";
    private boolean cachedBoundaryMode = true;

    private final Map<String, String> otherAliases = new HashMap<String, String>();
    private int nextAliasIndex = 1;
    private final Random rng = new Random();

    private boolean profileFieldSearched = false;
    private Field gameProfileField = null;
    private Method profileGetNameMethod = null;

    public static LocalNicker get() {
        return INSTANCE;
    }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getEditableFakeName() { return fakeName; }

    public void setEditableFakeName(String input) {
        if (input == null) input = "";
        if (input.length() > 16) input = input.substring(0, 16);
        this.fakeName = input; // Never forces a default mid-edit
    }

    public String getEffectiveFakeName() {
        return (fakeName == null || fakeName.trim().isEmpty()) ? "SlateUser" : fakeName.trim();
    }

    public boolean isWordBoundaryGuard() { return wordBoundaryGuard; }
    public void setWordBoundaryGuard(boolean v) { this.wordBoundaryGuard = v; }

    public boolean isHideOtherPlayers() { return hideOtherPlayers; }
    public void setHideOtherPlayers(boolean v) { this.hideOtherPlayers = v; }

    public void randomizeFakeName() {
        this.fakeName = RANDOM_POOL[rng.nextInt(RANDOM_POOL.length)];
    }

    public void resetOtherAliases() {
        otherAliases.clear();
        nextAliasIndex = 1;
    }

    public void refreshRealName(Minecraft client) {
        if (client == null || client.player == null) return;
        if (!profileFieldSearched) {
            profileFieldSearched = true;
            Class<?> cls = client.player.getClass();
            while (cls != null && cls != Object.class) {
                for (Field f : cls.getDeclaredFields()) {
                    if ("com.mojang.authlib.GameProfile".equals(f.getType().getName())) {
                        try {
                            f.setAccessible(true);
                            gameProfileField = f;
                            profileGetNameMethod = f.getType().getMethod("getName");
                        } catch (Throwable ignored) {}
                        break;
                    }
                }
                if (gameProfileField != null) break;
                cls = cls.getSuperclass();
            }
        }
        if (gameProfileField != null && profileGetNameMethod != null) {
            try {
                Object prof = gameProfileField.get(client.player);
                if (prof != null) {
                    Object n = profileGetNameMethod.invoke(prof);
                    if (n instanceof String && !((String) n).isEmpty()) {
                        this.realName = (String) n;
                    }
                }
            } catch (Throwable ignored) {}
        }
    }

    public String sanitize(String input) {
        if (!enabled || input == null || input.isEmpty() || realName.isEmpty()) {
            return input;
        }
        if (cachedPattern == null || !realName.equals(cachedPatternSource) || cachedBoundaryMode != wordBoundaryGuard) {
            String quoted = Pattern.quote(realName);
            String regex = wordBoundaryGuard
                    ? ("(?i)(?<![A-Za-z0-9_])" + quoted + "(?![A-Za-z0-9_])")
                    : ("(?i)" + quoted);
            cachedPattern = Pattern.compile(regex);
            cachedPatternSource = realName;
            cachedBoundaryMode = wordBoundaryGuard;
        }
        return cachedPattern.matcher(input).replaceAll(Matcher.quoteReplacement(getEffectiveFakeName()));
    }

    public String sanitizePlayerLabel(String rawName, boolean isSelf) {
        if (!enabled || rawName == null) return rawName;
        if (isSelf || (!realName.isEmpty() && rawName.equalsIgnoreCase(realName))) {
            return getEffectiveFakeName();
        }
        if (hideOtherPlayers) {
            String key = rawName.toLowerCase();
            String alias = otherAliases.get(key);
            if (alias == null) {
                alias = "Player_" + (nextAliasIndex++);
                otherAliases.put(key, alias);
            }
            return alias;
        }
        return sanitize(rawName);
    }

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("fakeName", fakeName);
        o.addProperty("wordBoundary", wordBoundaryGuard);
        o.addProperty("hideOthers", hideOtherPlayers);
        return o;
    }

    public void fromJson(JsonObject o) {
        if (o == null) return;
        if (o.has("enabled")) enabled = o.get("enabled").getAsBoolean();
        if (o.has("fakeName")) setEditableFakeName(o.get("fakeName").getAsString());
        if (o.has("wordBoundary")) wordBoundaryGuard = o.get("wordBoundary").getAsBoolean();
        if (o.has("hideOthers")) hideOtherPlayers = o.get("hideOthers").getAsBoolean();
    }
}
