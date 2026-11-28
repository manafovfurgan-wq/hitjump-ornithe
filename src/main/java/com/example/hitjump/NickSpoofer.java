package com.example.hitjump;

import net.minecraft.client.Minecraft;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

public class NickSpoofer {
    private static final String[] RANDOM_NICKS = {
            "WashedPlayer", "SilentBridge", "WoolClutch", "VoidWalker", "SkyStrider",
            "GhostClick", "IronRush", "BedGuard", "PixelStrafe", "NotSweating",
            "DriftBridger", "SafeRotator", "CritZero", "FrostWool", "ShadowPick"
    };
    private static final Random RANDOM = new Random();

    private static String cachedRealName = null;
    private static boolean profileSearched = false;
    private static Field profileField = null;
    private static Method profileGetNameMethod = null;

    private static final Map<String, String> otherPlayerAliases = new HashMap<String, String>();
    private static int nextAliasId = 1;

    public static void refreshRealName(Minecraft client) {
        if (client == null || client.player == null) {
            return;
        }
        if (cachedRealName != null && !cachedRealName.isEmpty()) {
            return;
        }
        if (!profileSearched) {
            profileSearched = true;
            Class<?> playerBase = HitJumpMod.getPlayerBaseClass(client.player);
            if (playerBase != null) {
                try {
                    for (Field f : playerBase.getDeclaredFields()) {
                        if (Modifier.isStatic(f.getModifiers())) continue;
                        if ("com.mojang.authlib.GameProfile".equals(f.getType().getName())) {
                            f.setAccessible(true);
                            profileField = f;
                            profileGetNameMethod = f.getType().getMethod("getName");
                            break;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        if (profileField != null && profileGetNameMethod != null) {
            try {
                Object prof = profileField.get(client.player);
                if (prof != null) {
                    Object n = profileGetNameMethod.invoke(prof);
                    if (n instanceof String && !((String) n).isEmpty()) {
                        cachedRealName = (String) n;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public static String getRealName() {
        Minecraft client = HitJumpMod.getCachedClient();
        if (cachedRealName == null && client != null) {
            refreshRealName(client);
        }
        return cachedRealName;
    }

    public static String pickRandomNick(String current) {
        for (int tries = 0; tries < 8; tries++) {
            String pick = RANDOM_NICKS[RANDOM.nextInt(RANDOM_NICKS.length)];
            if (current == null || !pick.equalsIgnoreCase(current)) {
                return pick;
            }
        }
        return "Player_" + (100 + RANDOM.nextInt(900));
    }

    public static void clearOtherAliases() {
        otherPlayerAliases.clear();
        nextAliasId = 1;
    }

    /**
     * Replaces the local player's real IGN with their spoofed nickname anywhere in a string (100% client-side).
     */
    public static String sanitize(String input) {
        if (input == null || input.isEmpty()) {
            return input;
        }
        HitJumpConfig config = HitJumpConfig.getInstance();
        if (!config.nickSpooferEnabled) {
            return input;
        }
        String real = getRealName();
        if (real == null || real.length() < 2) {
            return input;
        }
        String fake = (config.spoofedNick != null && !config.spoofedNick.trim().isEmpty())
                ? config.spoofedNick.trim()
                : "Player";

        return replaceIgnoreCase(input, real, fake, config.nickWordBoundaryGuard);
    }

    /**
     * Sanitizes a player nametag or tab entry, optionally anonymizing other players when Hide Other Players is ON.
     */
    public static String sanitizePlayerLabel(String rawLabel, String rawProfileName, boolean isSelf) {
        if (rawLabel == null || rawLabel.isEmpty()) {
            return rawLabel;
        }
        HitJumpConfig config = HitJumpConfig.getInstance();
        if (!config.nickSpooferEnabled) {
            return rawLabel;
        }
        String out = sanitize(rawLabel);
        if (!isSelf && config.hideOtherPlayers) {
            String key = (rawProfileName != null && !rawProfileName.isEmpty())
                    ? rawProfileName
                    : stripColorCodes(rawLabel).trim();
            if (!key.isEmpty()) {
                String real = getRealName();
                if (real == null || !key.equalsIgnoreCase(real)) {
                    String alias = getOrCreateAlias(key);
                    if (rawProfileName != null && !rawProfileName.isEmpty()) {
                        out = replaceIgnoreCase(out, rawProfileName, alias, false);
                    } else {
                        out = alias;
                    }
                }
            }
        }
        return out;
    }

    private static String getOrCreateAlias(String rawKey) {
        String lower = rawKey.toLowerCase();
        String existing = otherPlayerAliases.get(lower);
        if (existing != null) {
            return existing;
        }
        String created = "Player_" + nextAliasId++;
        if (otherPlayerAliases.size() > 256) {
            otherPlayerAliases.clear();
            nextAliasId = 1;
            created = "Player_" + nextAliasId++;
        }
        otherPlayerAliases.put(lower, created);
        return created;
    }

    private static String replaceIgnoreCase(String text, String target, String replacement, boolean guardWordBoundary) {
        int tLen = target.length();
        int len = text.length();
        if (tLen == 0 || len < tLen) {
            return text;
        }

        String lowerText = text.toLowerCase();
        String lowerTarget = target.toLowerCase();
        int idx = lowerText.indexOf(lowerTarget);
        if (idx < 0) {
            return text;
        }

        StringBuilder sb = new StringBuilder(len + 16);
        int pos = 0;
        while (idx >= 0) {
            boolean boundaryOk = true;
            if (guardWordBoundary) {
                if (idx > 0 && isIgnChar(text.charAt(idx - 1))) {
                    boundaryOk = false;
                }
                int after = idx + tLen;
                if (after < len && isIgnChar(text.charAt(after))) {
                    boundaryOk = false;
                }
            }
            if (boundaryOk) {
                sb.append(text, pos, idx);
                sb.append(replacement);
                pos = idx + tLen;
                idx = lowerText.indexOf(lowerTarget, pos);
            } else {
                idx = lowerText.indexOf(lowerTarget, idx + 1);
            }
        }
        if (pos == 0) {
            return text;
        }
        sb.append(text, pos, len);
        return sb.toString();
    }

    private static boolean isIgnChar(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_';
    }

    private static String stripColorCodes(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\u00A7' && i + 1 < s.length()) {
                i++;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
