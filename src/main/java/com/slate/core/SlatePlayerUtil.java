package com.slate.core;

import com.slate.render.SlateWorldUtil;
import net.minecraft.client.Minecraft;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SlatePlayerUtil {
    // KeyBinding discovery cache (keyed by vanilla LWJGL default keyCode)
    private static boolean keysSearched = false;
    private static Field mcOptionsField = null;
    private static Field kbDefaultCodeField = null;
    private static Field kbCurrentCodeField = null;
    private static Field kbPressedField = null;
    private static Field kbPressTimeField = null;
    private static final Map<Integer, Object> KEY_BY_DEFAULT = new HashMap<Integer, Object>();

    // Standard 1.8.9 default keyCodes
    public static final int DEF_FORWARD = 17; // W
    public static final int DEF_LEFT    = 30; // A
    public static final int DEF_BACK    = 31; // S
    public static final int DEF_RIGHT   = 32; // D
    public static final int DEF_JUMP    = 57; // Space
    public static final int DEF_SNEAK   = 42; // LShift
    public static final int DEF_SPRINT  = 29; // LCtrl
    public static final int DEF_ATTACK  = -100; // LMB
    public static final int DEF_USE     = -99;  // RMB

    // Entity rotation / ground / water / hurtTime fields
    private static boolean playerFieldsSearched = false;
    private static Field yawField = null, pitchField = null;
    private static Field prevYawField = null, prevPitchField = null;
    private static Field onGroundField = null;
    private static Field inWaterField = null;
    private static Method setSprintingMethod = null;
    private static Method isSneakingMethod = null;

    // Dynamic Minecraft int-timer fingerprinting (works under any obfuscation)
    private static Field attackCooldownField = null;
    private static Field itemUseCooldownField = null;
    private static final Map<Field, Integer> prevMcInts = new HashMap<Field, Integer>();
    private static List<Field> mcIntFields = null;

    // Dynamic LivingEntity jumpTicks fingerprinting (for NoJumpDelay)
    private static Field jumpCooldownField = null;
    private static List<Field> livingIntFields = null;
    private static final Map<Field, Integer> prevLivingInts = new HashMap<Field, Integer>();// Dynamic Minecraft int-timer fingerprinting (works under any obfuscation)
    private static Field attackCooldownField = null;
    private static Field itemUseCooldownField = null;
    private static final Map<Field, Integer> prevMcInts = new HashMap<Field, Integer>();
    private static List<Field> mcIntFields = null;

    // Damage / Hurt tracking on self
    private static float lastSelfHealth = -1.0F;
    private static long lastDamageMs = 0L;
    private static boolean tookDamageThisTick = false;

    public static void updateTickState(Minecraft mc) {
        tookDamageThisTick = false;
        if (mc == null || mc.player == null) {
            lastSelfHealth = -1.0F;
            return;
        }
        ensureKeys(mc);
        ensurePlayerFields(mc.player);
        fingerprintMcTimers(mc);
        fingerprintJumpTimer(mc);

        float hp = SlateWorldUtil.getEntityHealth(mc.player);
        if (hp >= 0.0F) {
            if (lastSelfHealth > 0.0F && hp < lastSelfHealth - 0.05F) {
                tookDamageThisTick = true;
                lastDamageMs = System.currentTimeMillis();
            }
            lastSelfHealth = hp;
        }
    }

    public static boolean didTakeDamageThisTick() {
        return tookDamageThisTick;
    }

    public static long msSinceLastDamage() {
        return (lastDamageMs == 0L) ? Long.MAX_VALUE : (System.currentTimeMillis() - lastDamageMs);
    }

    // ---------- KeyBinding Helpers ----------

    public static int getBoundCode(Minecraft mc, int defaultKeyCode) {
        ensureKeys(mc);
        Object kb = KEY_BY_DEFAULT.get(Integer.valueOf(defaultKeyCode));
        if (kb == null || kbCurrentCodeField == null) return defaultKeyCode;
        try {
            return kbCurrentCodeField.getInt(kb);
        } catch (Throwable ignored) {
            return defaultKeyCode;
        }
    }

    public static boolean isPhysicalKeyDown(Minecraft mc, int defaultKeyCode) {
        int code = getBoundCode(mc, defaultKeyCode);
        try {
            if (code < 0) return Mouse.isButtonDown(code + 100);
            if (code > 0) return Keyboard.isKeyDown(code);
        } catch (Throwable ignored) {}
        return false;
    }

    public static void setKeyPressed(Minecraft mc, int defaultKeyCode, boolean pressed) {
        ensureKeys(mc);
        Object kb = KEY_BY_DEFAULT.get(Integer.valueOf(defaultKeyCode));
        if (kb == null || kbPressedField == null) return;
        try {
            kbPressedField.setBoolean(kb, pressed);
        } catch (Throwable ignored) {}
    }

    public static void queueKeyClick(Minecraft mc, int defaultKeyCode) {
        ensureKeys(mc);
        Object kb = KEY_BY_DEFAULT.get(Integer.valueOf(defaultKeyCode));
        if (kb == null || kbPressTimeField == null) return;
        try {
            int cur = kbPressTimeField.getInt(kb);
            kbPressTimeField.setInt(kb, cur + 1);
        } catch (Throwable ignored) {}
    }

    public static void setSprinting(Object player, boolean state) {
        if (player == null) return;
        ensurePlayerFields(player);
        if (setSprintingMethod != null) {
            try {
                setSprintingMethod.invoke(player, Boolean.valueOf(state));
            } catch (Throwable ignored) {}
        }
    }

    // ---------- Minecraft Timer Helpers (NoHitDelay / FastPlace) ----------

    public static void capAttackCooldown(Minecraft mc, int maxTicks) {
        if (mc == null || attackCooldownField == null) return;
        try {
            int cur = attackCooldownField.getInt(mc);
            if (cur > maxTicks) {
                attackCooldownField.setInt(mc, maxTicks);
            }
        } catch (Throwable ignored) {}
    }

    public static void capItemUseCooldown(Minecraft mc, int maxTicks) {
        if (mc == null || itemUseCooldownField == null) return;
        try {
            int cur = itemUseCooldownField.getInt(mc);
            if (cur > maxTicks) {
                itemUseCooldownField.setInt(mc, maxTicks);
            }
        } catch (Throwable ignored) {}
    }

    public static void capJumpDelay(Minecraft mc, int maxTicks) {
        if (mc == null || mc.player == null || jumpCooldownField == null) return;
        try {
            int cur = jumpCooldownField.getInt(mc.player);
            if (cur > maxTicks && cur <= 12) {
                jumpCooldownField.setInt(mc.player, maxTicks);
            }
        } catch (Throwable ignored) {}
    }

    private static void fingerprintJumpTimer(Minecraft mc) {
        if (mc == null || mc.player == null || jumpCooldownField != null) return;
        if (livingIntFields == null) {
            livingIntFields = new ArrayList<Field>();
            Class<?> c = mc.player.getClass();
            while (c != null && c != Object.class && !c.getName().startsWith("java.")) {
                Class<?> sup = c.getSuperclass();
                if (sup == null || sup == Object.class) break; // Stop above Entity root
                for (Field f : c.getDeclaredFields()) {
                    if (!Modifier.isStatic(f.getModifiers()) && !Modifier.isFinal(f.getModifiers()) && f.getType() == int.class) {
                        f.setAccessible(true);
                        livingIntFields.add(f);
                        String fn = f.getName().toLowerCase();
                        if (fn.equals("jumpticks") || fn.equals("jumpcooldown") || fn.equals("jumpingcooldown")) {
                            jumpCooldownField = f;
                        }
                    }
                }
                c = sup;
            }
        }
        if (jumpCooldownField != null) return;

        boolean spaceDown = isPhysicalKeyDown(mc, DEF_JUMP);
        for (int i = 0; i < livingIntFields.size(); i++) {
            Field f = livingIntFields.get(i);
            try {
                int val = f.getInt(mc.player);
                Integer prevObj = prevLivingInts.get(f);
                int prev = (prevObj != null) ? prevObj.intValue() : val;
                if (spaceDown && prev <= 1 && val == 10) {
                    jumpCooldownField = f;
                    return;
                }
                prevLivingInts.put(f, Integer.valueOf(val));
            } catch (Throwable ignored) {}
        }
    }

    // ---------- Rotation, Ground & Weapon Checks ----------

    public static float getYaw(Object player) {
        ensurePlayerFields(player);
        if (player == null || yawField == null) return 0.0F;
        try { return yawField.getFloat(player); } catch (Throwable ignored) { return 0.0F; }
    }

    public static float getPitch(Object player) {
        ensurePlayerFields(player);
        if (player == null || pitchField == null) return 0.0F;
        try { return pitchField.getFloat(player); } catch (Throwable ignored) { return 0.0F; }
    }

    public static void setRotation(Object player, float yaw, float pitch) {
        ensurePlayerFields(player);
        if (player == null || yawField == null || pitchField == null) return;
        float clampedPitch = Math.max(-90.0F, Math.min(90.0F, pitch));
        try {
            yawField.setFloat(player, yaw);
            pitchField.setFloat(player, clampedPitch);
        } catch (Throwable ignored) {}
    }

    public static boolean isOnGround(Object player) {
        ensurePlayerFields(player);
        if (player != null && onGroundField != null) {
            try { return onGroundField.getBoolean(player); } catch (Throwable ignored) {}
        }
        double[] mot = SlateWorldUtil.getEntityMotion(player);
        return Math.abs(mot[1]) < 0.09D;
    }

    public static boolean isInWater(Object player) {
        ensurePlayerFields(player);
        if (player != null && inWaterField != null) {
            try { return inWaterField.getBoolean(player); } catch (Throwable ignored) {}
        }
        return false;
    }

    public static boolean isSneaking(Object player) {
        ensurePlayerFields(player);
        if (player != null && isSneakingMethod != null) {
            try {
                Object res = isSneakingMethod.invoke(player);
                if (res instanceof Boolean) return ((Boolean) res).booleanValue();
            } catch (Throwable ignored) {}
        }
        return false;
    }

    public static boolean isHoldingWeapon(Object player) {
        Object held = SlateWorldUtil.getHeldItem(player);
        if (held == null) return false;
        String s = held.toString().toLowerCase();
        return s.contains("sword") || s.contains("hatchet") || s.contains("axe") || s.contains("stick");
    }

    public static boolean isHoldingBlock(Object player) {
        Object held = SlateWorldUtil.getHeldItem(player);
        if (held == null) return false;
        String s = held.toString().toLowerCase();
        return s.contains("tile.") || s.contains("wool") || s.contains("cloth") || s.contains("wood")
                || s.contains("stone") || s.contains("sandstone") || s.contains("clay") || s.contains("obsidian")
                || s.contains("glass") || s.contains("sponge") || s.contains("ladder");
    }

    public static float wrapDegrees(float deg) {
        float d = deg % 360.0F;
        if (d >= 180.0F) d -= 360.0F;
        if (d < -180.0F) d += 360.0F;
        return d;
    }

    public static Object findClosestEnemyInRange(Minecraft mc, double maxRange, boolean ignoreTeams, boolean ignoreInvis) {
        if (mc == null || mc.player == null) return null;
        List<?> players = SlateWorldUtil.getLoadedPlayers(mc);
        double[] myB = SlateWorldUtil.getEntityBounds(mc.player, 1.0F);
        if (myB == null) return null;

        Object best = null;
        double bestDistSq = maxRange * maxRange;

        for (int i = 0; i < players.size(); i++) {
            Object p = players.get(i);
            if (p == null || p == mc.player || SlateWorldUtil.isEntityDead(p)) continue;
            if (ignoreTeams && SlateWorldUtil.areTeammates(mc.player, p)) continue;
            if (ignoreInvis && SlateWorldUtil.isEntityInvisible(p)) continue;

            double[] b = SlateWorldUtil.getEntityBounds(p, 1.0F);
            if (b == null) continue;
            double dx = b[6] - myB[6];
            double dy = b[7] - myB[7];
            double dz = b[8] - myB[8];
            double dSq = dx * dx + dy * dy + dz * dz;
            if (dSq <= bestDistSq) {
                bestDistSq = dSq;
                best = p;
            }
        }
        return best;
    }

    // ---------- Internal Reflection Discovery ----------

    private static void fingerprintMcTimers(Minecraft mc) {
        if (mcIntFields == null) {
            mcIntFields = new ArrayList<Field>();
            for (Field f : mc.getClass().getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) && !Modifier.isFinal(f.getModifiers()) && f.getType() == int.class) {
                    f.setAccessible(true);
                    mcIntFields.add(f);
                    String fn = f.getName().toLowerCase();
                    if (fn.equals("attackcooldown") || fn.equals("leftclickcounter")) attackCooldownField = f;
                    else if (fn.equals("itemusecooldown") || fn.equals("rightclickdelaytimer")) itemUseCooldownField = f;
                }
            }
        }
        if (attackCooldownField != null && itemUseCooldownField != null) return;

        boolean lmb = Mouse.isButtonDown(0);
        boolean rmb = Mouse.isButtonDown(1);
        for (int i = 0; i < mcIntFields.size(); i++) {
            Field f = mcIntFields.get(i);
            try {
                int val = f.getInt(mc);
                Integer prevObj = prevMcInts.get(f);
                int prev = (prevObj != null) ? prevObj.intValue() : val;
                if (attackCooldownField == null && lmb && prev <= 1 && val == 10 && f != itemUseCooldownField) {
                    attackCooldownField = f;
                }
                if (itemUseCooldownField == null && rmb && prev <= 1 && val == 4 && f != attackCooldownField) {
                    itemUseCooldownField = f;
                }
                prevMcInts.put(f, Integer.valueOf(val));
            } catch (Throwable ignored) {}
        }
    }

    private static void ensureKeys(Minecraft mc) {
        if (keysSearched || mc == null) return;
        keysSearched = true;
        try {
            for (Field f : mc.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                String tn = f.getType().getName();
                if (tn.startsWith("java.") || tn.startsWith("org.") || tn.startsWith("com.google.")) continue;
                f.setAccessible(true);
                Object opts = f.get(mc);
                if (opts == null) continue;

                // Identify KeyBinding type: appears 12+ times as instance fields on GameOptions
                Map<Class<?>, List<Field>> typeCounts = new HashMap<Class<?>, List<Field>>();
                for (Field of : opts.getClass().getDeclaredFields()) {
                    if (Modifier.isStatic(of.getModifiers()) || of.getType().isPrimitive() || of.getType().isArray()) continue;
                    Class<?> ot = of.getType();
                    if (ot.getName().startsWith("java.")) continue;
                    List<Field> list = typeCounts.get(ot);
                    if (list == null) {
                        list = new ArrayList<Field>();
                        typeCounts.put(ot, list);
                    }
                    list.add(of);
                }

                Class<?> kbClass = null;
                List<Field> kbFields = null;
                for (Map.Entry<Class<?>, List<Field>> e : typeCounts.entrySet()) {
                    if (e.getValue().size() >= 12) {
                        kbClass = e.getKey();
                        kbFields = e.getValue();
                        break;
                    }
                }
                if (kbClass == null || kbFields == null) continue;

                mcOptionsField = f;
                for (Field kf : kbClass.getDeclaredFields()) {
                    if (Modifier.isStatic(kf.getModifiers())) continue;
                    kf.setAccessible(true);
                    if (kf.getType() == int.class) {
                        if (Modifier.isFinal(kf.getModifiers())) {
                            kbDefaultCodeField = kf;
                        } else if (kbCurrentCodeField == null) {
                            kbCurrentCodeField = kf;
                        } else if (kbPressTimeField == null) {
                            kbPressTimeField = kf;
                        }
                    } else if (kf.getType() == boolean.class) {
                        kbPressedField = kf;
                    }
                }

                if (kbDefaultCodeField != null) {
                    for (int i = 0; i < kbFields.size(); i++) {
                        Field kbf = kbFields.get(i);
                        kbf.setAccessible(true);
                        Object kbObj = kbf.get(opts);
                        if (kbObj != null) {
                            int defCode = kbDefaultCodeField.getInt(kbObj);
                            KEY_BY_DEFAULT.put(Integer.valueOf(defCode), kbObj);
                        }
                    }
                }
                return;
            }
        } catch (Throwable ignored) {}
    }

    private static void ensurePlayerFields(Object player) {
        if (playerFieldsSearched || player == null) return;
        playerFieldsSearched = true;
        try {
            // Find Entity root class
            Class<?> cls = player.getClass();
            Class<?> entityRoot = cls;
            while (cls != null && cls != Object.class && !cls.getName().startsWith("java.")) {
                entityRoot = cls;
                cls = cls.getSuperclass();
            }

            // First check explicit names, then fall back to exact 1.8.9 Entity layout
            Field[] fields = entityRoot.getDeclaredFields();
            int doubleSeen = 0;
            List<Field> floatsAfterMotion = new ArrayList<Field>();
            for (int i = 0; i < fields.length; i++) {
                Field f = fields[i];
                if (Modifier.isStatic(f.getModifiers())) continue;
                String fn = f.getName().toLowerCase();
                f.setAccessible(true);
                if (f.getType() == double.class) {
                    doubleSeen++;
                } else if (f.getType() == float.class) {
                    if (fn.equals("yaw") || fn.equals("rotationyaw")) yawField = f;
                    else if (fn.equals("pitch") || fn.equals("rotationpitch")) pitchField = f;
                    else if (fn.equals("prevyaw") || fn.equals("prevrotationyaw")) prevYawField = f;
                    else if (fn.equals("prevpitch") || fn.equals("prevrotationpitch")) prevPitchField = f;
                    if (doubleSeen >= 9 && floatsAfterMotion.size() < 4) {
                        floatsAfterMotion.add(f);
                    }
                } else if (f.getType() == boolean.class) {
                    if (fn.equals("onground")) onGroundField = f;
                    else if (fn.equals("inwater") || fn.equals("touchingwater")) inWaterField = f;
                }
            }

            if (yawField == null && floatsAfterMotion.size() >= 4) {
                yawField = floatsAfterMotion.get(0);
                pitchField = floatsAfterMotion.get(1);
                prevYawField = floatsAfterMotion.get(2);
                prevPitchField = floatsAfterMotion.get(3);
            }

            // Locate setSprinting(boolean) and isSneaking()
            for (Method m : player.getClass().getMethods()) {
                String mn = m.getName().toLowerCase();
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 1 && p[0] == boolean.class && m.getReturnType() == void.class && mn.contains("sprint")) {
                    setSprintingMethod = m;
                } else if (p.length == 0 && m.getReturnType() == boolean.class && mn.contains("sneak")) {
                    isSneakingMethod = m;
                }
            }
        } catch (Throwable ignored) {}
    }
}
