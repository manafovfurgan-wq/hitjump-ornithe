package com.slate.render;

import com.slate.core.SlateGlState;
import net.minecraft.client.Minecraft;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.FloatBuffer;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SlateWorldUtil {
    private static final FloatBuffer MV_BUF = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer PR_BUF = BufferUtils.createFloatBuffer(16);
    private static final float[] MODELVIEW = new float[16];
    private static final float[] PROJECTION = new float[16];

    public static boolean matricesValid = false;
    public static double camX = 0.0D, camY = 0.0D, camZ = 0.0D;
    public static float lastTickDelta = 0.0F;

    private static boolean entityFieldsSearched = false;
    private static Field prevXField, prevYField, prevZField;
    private static Field curXField, curYField, curZField;
    private static Field motXField, motYField, motZField;
    private static Field widthField, heightField;
    private static Field deadField = null;
    private static Field dataTrackerField = null;
    private static Field trackerMapField = null;
    private static Field watchableValField = null;

    private static boolean nameMethodSearched = false;
    private static Method entityGetNameMethod = null;
    private static Method entityDisplayNameMethod = null;

    // Crosshair HitResult reflection cache
    private static boolean hitResultSearched = false;
    private static Field mcHitResultField = null;
    private static Field hitTypeEnumField = null;
    private static Field hitSideEnumField = null;
    private static Field hitBlockPosField = null;
    private static Field posXField = null, posYField = null, posZField = null;

    // Player Inventory & Bow Charge reflection cache
    private static boolean invSearched = false;
    private static Class<?> playerBaseClass = null;
    private static Field playerInvField = null;
    private static Field invMainField = null;
    private static Field invArmorField = null;
    private static Field invSelectedField = null;
    private static Field itemInUseField = null;
    private static Field itemInUseCountField = null;
    private static Field stackNbtField = null;

    // World raytrace cache
    private static boolean raySearched = false;
    private static Method rayTraceMethod = null;
    private static Constructor<?> vec3Ctor = null;
    private static Field rayHitTypeField = null;
    private static Field rayHitVecField = null;
    private static Field vecXField = null, vecYField = null, vecZField = null;

    // TNT fuse cache
    private static Class<?> cachedTntClass = null;
    private static Field cachedTntFuseField = null;

    private static final Pattern ENCH_PATTERN_A = Pattern.compile("lvl:(\\d+)s,id:(\\d+)s");
    private static final Pattern ENCH_PATTERN_B = Pattern.compile("id:(\\d+)s,lvl:(\\d+)s");

    public static void captureFrame(Minecraft mc, float tickDelta, double cx, double cy, double cz) {
        if (mc == null || mc.player == null) {
            matricesValid = false;
            return;
        }
        camX = cx;
        camY = cy;
        camZ = cz;
        lastTickDelta = tickDelta;

        MV_BUF.clear();
        PR_BUF.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MV_BUF);
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, PR_BUF);
        MV_BUF.get(MODELVIEW);
        PR_BUF.get(PROJECTION);
        matricesValid = true;

        ensureEntityFields(mc.player);
    }

    /** Exact camera forward unit vector extracted directly from OpenGL ModelView matrix. */
    public static double[] getCameraForward() {
        if (!matricesValid) return new double[]{0.0D, 0.0D, 1.0D};
        double fx = -MODELVIEW[2];
        double fy = -MODELVIEW[6];
        double fz = -MODELVIEW[10];
        double len = Math.sqrt(fx * fx + fy * fy + fz * fz);
        if (len < 1.0E-5D) return new double[]{0.0D, 0.0D, 1.0D};
        return new double[]{fx / len, fy / len, fz / len};
    }

    /** Exact camera right unit vector extracted directly from OpenGL ModelView matrix. */
    public static double[] getCameraRight() {
        if (!matricesValid) return new double[]{1.0D, 0.0D, 0.0D};
        double rx = MODELVIEW[0];
        double ry = MODELVIEW[4];
        double rz = MODELVIEW[8];
        double len = Math.sqrt(rx * rx + ry * ry + rz * rz);
        if (len < 1.0E-5D) return new double[]{1.0D, 0.0D, 0.0D};
        return new double[]{rx / len, ry / len, rz / len};
    }

    public static float[] projectToScreen(double relX, double relY, double relZ, int screenW, int screenH) {
        if (!matricesValid) return null;
        float x = (float) relX;
        float y = (float) relY;
        float z = (float) relZ;

        float ex = MODELVIEW[0] * x + MODELVIEW[4] * y + MODELVIEW[8] * z + MODELVIEW[12];
        float ey = MODELVIEW[1] * x + MODELVIEW[5] * y + MODELVIEW[9] * z + MODELVIEW[13];
        float ez = MODELVIEW[2] * x + MODELVIEW[6] * y + MODELVIEW[10] * z + MODELVIEW[14];
        float ew = MODELVIEW[3] * x + MODELVIEW[7] * y + MODELVIEW[11] * z + MODELVIEW[15];

        float cx = PROJECTION[0] * ex + PROJECTION[4] * ey + PROJECTION[8] * ez + PROJECTION[12] * ew;
        float cy = PROJECTION[1] * ex + PROJECTION[5] * ey + PROJECTION[9] * ez + PROJECTION[13] * ew;
        float cz = PROJECTION[2] * ex + PROJECTION[6] * ey + PROJECTION[10] * ez + PROJECTION[14] * ew;
        float cw = PROJECTION[3] * ex + PROJECTION[7] * ey + PROJECTION[11] * ez + PROJECTION[15] * ew;

        if (cw <= 0.0001F) return null;
        float ndcX = cx / cw;
        float ndcY = cy / cw;
        float ndcZ = cz / cw;
        if (ndcZ < -1.0F || ndcZ > 1.0F) return null;

        float sx = (ndcX * 0.5F + 0.5F) * screenW;
        float sy = (1.0F - (ndcY * 0.5F + 0.5F)) * screenH;
        return new float[]{sx, sy, ndcZ};
    }

    public static List<?> getLoadedEntities(Minecraft mc) {
        if (mc == null || mc.world == null || mc.player == null) return Collections.emptyList();
        List<?> best = null;
        try {
            Class<?> wc = mc.world.getClass();
            while (wc != null && wc != Object.class && !wc.getName().startsWith("java.")) {
                for (Field f : wc.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || !List.class.isAssignableFrom(f.getType())) continue;
                    f.setAccessible(true);
                    Object v = f.get(mc.world);
                    if (v instanceof List) {
                        List<?> l = (List<?>) v;
                        if (l.contains(mc.player) && (best == null || l.size() > best.size())) {
                            best = l;
                        }
                    }
                }
                wc = wc.getSuperclass();
            }
        } catch (Throwable ignored) {}
        return (best != null) ? best : Collections.emptyList();
    }

    public static List<?> getLoadedPlayers(Minecraft mc) {
        if (mc == null || mc.world == null || mc.player == null) return Collections.emptyList();
        List<?> smallest = null;
        try {
            Class<?> wc = mc.world.getClass();
            while (wc != null && wc != Object.class && !wc.getName().startsWith("java.")) {
                for (Field f : wc.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || !List.class.isAssignableFrom(f.getType())) continue;
                    f.setAccessible(true);
                    Object v = f.get(mc.world);
                    if (v instanceof List) {
                        List<?> l = (List<?>) v;
                        if (l.contains(mc.player) && (smallest == null || l.size() < smallest.size())) {
                            smallest = l;
                        }
                    }
                }
                wc = wc.getSuperclass();
            }
        } catch (Throwable ignored) {}
        return (smallest != null) ? smallest : Collections.emptyList();
    }

    public static boolean isPlayerEntity(Minecraft mc, Object entity) {
        if (mc == null || entity == null || mc.player == null) return false;
        Class<?> playerSuper = mc.player.getClass().getSuperclass();
        if (playerSuper != null && playerSuper.getSuperclass() != null) {
            return playerSuper.getSuperclass().isInstance(entity);
        }
        return getLoadedPlayers(mc).contains(entity);
    }

    public static double[] getEntityBounds(Object ent, float tickDelta) {
        if (ent == null) return null;
        ensureEntityFields(ent);
        if (curXField == null || prevXField == null) return null;
        try {
            double px = prevXField.getDouble(ent);
            double py = prevYField.getDouble(ent);
            double pz = prevZField.getDouble(ent);
            double x = px + (curXField.getDouble(ent) - px) * tickDelta;
            double y = py + (curYField.getDouble(ent) - py) * tickDelta;
            double z = pz + (curZField.getDouble(ent) - pz) * tickDelta;

            double w = 0.6D;
            double h = 1.8D;
            if (widthField != null && heightField != null) {
                float wf = widthField.getFloat(ent);
                float hf = heightField.getFloat(ent);
                if (wf > 0.05F && wf < 10.0F) w = wf;
                if (hf > 0.05F && hf < 10.0F) h = hf;
            }
            double hw = w * 0.5D;
            return new double[]{
                    x - hw, y, z - hw,
                    x + hw, y + h, z + hw,
                    x, y + h * 0.5D, z,
                    w, h
            };
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static double[] getEntityMotion(Object ent) {
        if (ent == null || motXField == null) return new double[]{0.0D, 0.0D, 0.0D};
        try {
            return new double[]{motXField.getDouble(ent), motYField.getDouble(ent), motZField.getDouble(ent)};
        } catch (Throwable ignored) {
            return new double[]{0.0D, 0.0D, 0.0D};
        }
    }

    public static double distanceToCam(double x, double y, double z) {
        double dx = x - camX;
        double dy = y - camY;
        double dz = z - camZ;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public static boolean isEntityDead(Object ent) {
        if (ent == null) return true;
        if (deadField != null) {
            try {
                if (deadField.getBoolean(ent)) return true;
            } catch (Throwable ignored) {}
        }
        float hp = getEntityHealth(ent);
        return (hp >= 0.0F && hp <= 0.001F);
    }

    public static boolean isEntityInvisible(Object ent) {
        if (ent == null) return false;
        Object flagsObj = readDataTrackerValue(ent, 0);
        if (flagsObj instanceof Byte) {
            return ((((Byte) flagsObj).byteValue() & 32) != 0);
        }
        try {
            Method m = ent.getClass().getMethod("isInvisible");
            Object res = m.invoke(ent);
            if (res instanceof Boolean) return ((Boolean) res).booleanValue();
        } catch (Throwable ignored) {}
        return false;
    }

    public static float getEntityHealth(Object ent) {
        Object val = readDataTrackerValue(ent, 6);
        if (val instanceof Float) {
            return ((Float) val).floatValue();
        }
        return -1.0F;
    }

    public static String getEntityDisplayName(Object ent) {
        if (ent == null) return "";
        if (!nameMethodSearched) {
            nameMethodSearched = true;
            for (Method m : ent.getClass().getMethods()) {
                if (m.getParameterTypes().length != 0) continue;
                String n = m.getName().toLowerCase();
                if (m.getReturnType() == String.class && (n.contains("name") || n.equals("getname"))) {
                    if (entityGetNameMethod == null) entityGetNameMethod = m;
                } else if (n.contains("displayname")) {
                    entityDisplayNameMethod = m;
                }
            }
        }
        try {
            if (entityDisplayNameMethod != null) {
                Object comp = entityDisplayNameMethod.invoke(ent);
                if (comp != null) {
                    for (Method cm : comp.getClass().getMethods()) {
                        if (cm.getParameterTypes().length == 0 && cm.getReturnType() == String.class
                                && cm.getName().toLowerCase().contains("formatted")) {
                            Object s = cm.invoke(comp);
                            if (s instanceof String && !((String) s).isEmpty()) return (String) s;
                        }
                    }
                }
            }
            if (entityGetNameMethod != null) {
                Object s = entityGetNameMethod.invoke(ent);
                if (s instanceof String) return (String) s;
            }
        } catch (Throwable ignored) {}
        return "";
    }

    // ---------- Crosshair Targeted Block Detection ----------

    /** Returns [blockX, blockY, blockZ, faceOrdinal (0=DOWN,1=UP,2=N,3=S,4=W,5=E)] or null. */
    public static int[] getCrosshairBlockHit(Minecraft mc) {
        if (mc == null) return null;
        ensureHitResultFields(mc);
        if (mcHitResultField == null || hitTypeEnumField == null || hitBlockPosField == null) return null;
        try {
            Object hit = mcHitResultField.get(mc);
            if (hit == null) return null;
            Object typeEnum = hitTypeEnumField.get(hit);
            if (!(typeEnum instanceof Enum) || ((Enum<?>) typeEnum).ordinal() != 1) return null; // 1 = BLOCK

            Object pos = hitBlockPosField.get(hit);
            if (pos == null) return null;
            if (posXField == null) {
                Class<?> pc = pos.getClass();
                while (pc != null && pc != Object.class) {
                    Field[] ints = new Field[3];
                    int c = 0;
                    for (Field f : pc.getDeclaredFields()) {
                        if (!Modifier.isStatic(f.getModifiers()) && f.getType() == int.class) {
                            f.setAccessible(true);
                            if (c < 3) ints[c++] = f;
                        }
                    }
                    if (c == 3) {
                        posXField = ints[0];
                        posYField = ints[1];
                        posZField = ints[2];
                        break;
                    }
                    pc = pc.getSuperclass();
                }
            }
            if (posXField == null) return null;
            int bx = posXField.getInt(pos);
            int by = posYField.getInt(pos);
            int bz = posZField.getInt(pos);
            int face = 1;
            if (hitSideEnumField != null) {
                Object side = hitSideEnumField.get(hit);
                if (side instanceof Enum) face = ((Enum<?>) side).ordinal();
            }
            return new int[]{bx, by, bz, face};
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void ensureHitResultFields(Minecraft mc) {
        if (hitResultSearched || mc == null) return;
        hitResultSearched = true;
        try {
            for (Field f : mc.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                Class<?> t = f.getType();
                if (t.getName().startsWith("java.") || t.getName().startsWith("org.")) continue;
                Field enum3 = null, enum6 = null, posF = null;
                for (Field hf : t.getDeclaredFields()) {
                    if (Modifier.isStatic(hf.getModifiers())) continue;
                    Class<?> ht = hf.getType();
                    if (ht.isEnum() && ht.getEnumConstants() != null) {
                        int len = ht.getEnumConstants().length;
                        if (len == 3) enum3 = hf;
                        else if (len == 6) enum6 = hf;
                    } else if (!ht.isPrimitive() && !ht.isArray() && !ht.getName().startsWith("java.")) {
                        // Check if this type or its superclass holds exactly 3 ints (BlockPos / Vec3i)
                        Class<?> check = ht;
                        while (check != null && check != Object.class) {
                            int ic = 0;
                            for (Field cf : check.getDeclaredFields()) {
                                if (!Modifier.isStatic(cf.getModifiers()) && cf.getType() == int.class) ic++;
                            }
                            if (ic == 3) { posF = hf; break; }
                            check = check.getSuperclass();
                        }
                    }
                }
                if (enum3 != null && enum6 != null && posF != null) {
                    f.setAccessible(true);
                    enum3.setAccessible(true);
                    enum6.setAccessible(true);
                    posF.setAccessible(true);
                    mcHitResultField = f;
                    hitTypeEnumField = enum3;
                    hitSideEnumField = enum6;
                    hitBlockPosField = posF;
                    return;
                }
            }
        } catch (Throwable ignored) {}
    }

    // ---------- Inventory, Bow Charge, Enchants & Gear Scoring ----------

    public static Object getHeldItem(Object player) {
        ensurePlayerInvFields(player);
        if (player == null || playerInvField == null || invMainField == null || invSelectedField == null) return null;
        try {
            Object inv = playerInvField.get(player);
            if (inv == null) return null;
            Object[] main = (Object[]) invMainField.get(inv);
            int sel = invSelectedField.getInt(inv);
            if (main != null && sel >= 0 && sel < main.length) return main[sel];
        } catch (Throwable ignored) {}
        return null;
    }

    public static Object[] getArmorArray(Object player) {
        ensurePlayerInvFields(player);
        if (player == null || playerInvField == null || invArmorField == null) return null;
        try {
            Object inv = playerInvField.get(player);
            if (inv != null) {
                Object arr = invArmorField.get(inv);
                if (arr instanceof Object[]) return (Object[]) arr;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public static int getBowChargeTicks(Object player) {
        ensurePlayerInvFields(player);
        if (player == null || itemInUseField == null || itemInUseCountField == null) return 0;
        try {
            Object inUse = itemInUseField.get(player);
            if (inUse == null || !inUse.toString().toLowerCase().contains("bow")) return 0;
            int count = itemInUseCountField.getInt(player);
            if (count <= 0) return 0;
            return Math.max(1, 72000 - count);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public static String getStackNbtString(Object itemStack) {
        if (itemStack == null) return "";
        try {
            if (stackNbtField == null) {
                for (Field f : itemStack.getClass().getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive() || f.getType().isArray()) continue;
                    String tn = f.getType().getName().toLowerCase();
                    if (tn.contains("nbt") || tn.contains("compound") || (!tn.startsWith("java.") && f.getType().getDeclaredFields().length <= 3)) {
                        f.setAccessible(true);
                        Object v = f.get(itemStack);
                        if (v != null && v.toString().startsWith("{")) {
                            stackNbtField = f;
                            return v.toString();
                        }
                    }
                }
                return "";
            }
            Object v = stackNbtField.get(itemStack);
            return (v != null) ? v.toString() : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static int getEnchantLevel(Object itemStack, int enchantId) {
        String nbt = getStackNbtString(itemStack);
        if (nbt.isEmpty() || !nbt.contains("ench:")) return 0;
        Matcher ma = ENCH_PATTERN_A.matcher(nbt);
        while (ma.find()) {
            if (Integer.parseInt(ma.group(2)) == enchantId) return Integer.parseInt(ma.group(1));
        }
        Matcher mb = ENCH_PATTERN_B.matcher(nbt);
        while (mb.find()) {
            if (Integer.parseInt(mb.group(1)) == enchantId) return Integer.parseInt(mb.group(2));
        }
        return 0;
    }

    public static String formatShortEquipmentTag(Object itemStack) {
        if (itemStack == null) return "";
        String s = itemStack.toString().toLowerCase();
        String base = "";
        if (s.contains("sworddiamond")) base = "\u00A7bDSwd";
        else if (s.contains("swordiron")) base = "\u00A7fISwd";
        else if (s.contains("swordstone")) base = "\u00A77SSwd";
        else if (s.contains("swordwood") || s.contains("swordgold")) base = "\u00A7eWSwd";
        else if (s.contains("item.bow")) base = "\u00A76Bow";
        else if (s.contains("applegold")) base = "\u00A7eGApp";
        else if (s.contains("fireball")) base = "\u00A7cFB";
        else if (s.contains("enderpearl")) base = "\u00A75EP";
        else if (s.contains("stick")) base = "\u00A76Stick";
        else if (s.contains("pickaxe")) base = "\u00A77Pick";
        else if (s.contains("hatchet") || s.contains("axe")) base = "\u00A77Axe";
        else if (s.contains("shears")) base = "\u00A7fShr";
        else if (s.contains("cloth") || s.contains("wool")) base = "\u00A7fWool";
        else if (s.contains("helmet") || s.contains("chestplate") || s.contains("leggings") || s.contains("boots")) {
            if (s.contains("diamond")) base = "\u00A7bD";
            else if (s.contains("iron")) base = "\u00A7fI";
            else if (s.contains("chain")) base = "\u00A77C";
            else if (s.contains("gold")) base = "\u00A7eG";
            else base = "\u00A76L";
        }
        if (base.isEmpty()) return "";

        int sharp = getEnchantLevel(itemStack, 16);
        int prot = getEnchantLevel(itemStack, 0);
        int power = getEnchantLevel(itemStack, 48);
        int kb = getEnchantLevel(itemStack, 19);
        if (sharp > 0) base += " S" + sharp;
        if (prot > 0) base += "P" + prot;
        if (power > 0) base += " Pw" + power;
        if (kb > 0) base += " KB" + kb;
        return base;
    }

    public static double estimateCombatPower(Object player) {
        if (player == null) return 1.0D;
        double weapon = 1.0D;
        Object held = getHeldItem(player);
        if (held != null) {
            String s = held.toString().toLowerCase();
            if (s.contains("sworddiamond")) weapon = 7.0D;
            else if (s.contains("swordiron")) weapon = 6.0D;
            else if (s.contains("swordstone")) weapon = 5.0D;
            else if (s.contains("swordwood") || s.contains("swordgold")) weapon = 4.0D;
            else if (s.contains("hatchetdiamond") || s.contains("axediamond")) weapon = 6.0D;
            else if (s.contains("hatchetiron") || s.contains("axeiron")) weapon = 5.0D;
            weapon += getEnchantLevel(held, 16) * 1.25D;
        }
        double armor = 0.0D;
        Object[] arm = getArmorArray(player);
        if (arm != null) {
            for (int i = 0; i < arm.length; i++) {
                if (arm[i] == null) continue;
                String a = arm[i].toString().toLowerCase();
                if (a.contains("diamond")) armor += 4.5D;
                else if (a.contains("iron")) armor += 3.0D;
                else if (a.contains("chain") || a.contains("gold")) armor += 2.0D;
                else armor += 1.0D;
                armor += getEnchantLevel(arm[i], 0) * 0.75D;
            }
        }
        return weapon * 1.4D + armor;
    }

    private static void ensurePlayerInvFields(Object player) {
        if (invSearched || player == null) return;
        invSearched = true;
        try {
            Class<?> cls = player.getClass();
            while (cls != null && cls != Object.class && !cls.getName().startsWith("java.")) {
                Field[] pFields = cls.getDeclaredFields();
                for (int fIdx = 0; fIdx < pFields.length; fIdx++) {
                    Field f = pFields[fIdx];
                    if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                    Field[] ivs;
                    try { ivs = f.getType().getDeclaredFields(); } catch (Throwable ignored) { continue; }
                    for (int i = 0; i <= ivs.length - 4; i++) {
                        if (!Modifier.isStatic(ivs[i].getModifiers()) && ivs[i].getType().isArray()
                                && !Modifier.isStatic(ivs[i + 1].getModifiers()) && ivs[i + 1].getType().isArray()
                                && !Modifier.isStatic(ivs[i + 2].getModifiers()) && ivs[i + 2].getType() == int.class
                                && !Modifier.isStatic(ivs[i + 3].getModifiers()) && ivs[i + 3].getType() == cls) {
                            f.setAccessible(true);
                            ivs[i].setAccessible(true);
                            ivs[i + 1].setAccessible(true);
                            ivs[i + 2].setAccessible(true);
                            playerBaseClass = cls;
                            playerInvField = f;
                            invMainField = ivs[i];
                            invArmorField = ivs[i + 1];
                            invSelectedField = ivs[i + 2];
                            break;
                        }
                    }
                    if (playerInvField != null) break;
                }
                if (playerBaseClass != null) break;
                cls = cls.getSuperclass();
            }

            if (playerBaseClass != null && invMainField != null) {
                Class<?> stackCls = invMainField.getType().getComponentType();
                Field[] pFields = playerBaseClass.getDeclaredFields();
                for (int i = 0; i < pFields.length - 1; i++) {
                    // FIXED: itemInUse is NON-STATIC ItemStack followed immediately by int itemInUseCount!
                    if (!Modifier.isStatic(pFields[i].getModifiers()) && pFields[i].getType() == stackCls
                            && !Modifier.isStatic(pFields[i + 1].getModifiers()) && pFields[i + 1].getType() == int.class) {
                        pFields[i].setAccessible(true);
                        pFields[i + 1].setAccessible(true);
                        itemInUseField = pFields[i];
                        itemInUseCountField = pFields[i + 1];
                        break;
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    // ---------- Team Detection & TNT / Projectile Helpers ----------

    public static char getTeamColorCode(Object player) {
        String formatted = getEntityDisplayName(player);
        if (formatted == null || formatted.isEmpty()) return 0;
        for (int i = 0; i < formatted.length() - 1; i++) {
            if (formatted.charAt(i) == '\u00A7') {
                char code = Character.toLowerCase(formatted.charAt(i + 1));
                if ((code >= '0' && code <= '9') || (code >= 'a' && code <= 'f')) {
                    if (code != 'f' && code != '7') return code;
                }
            }
        }
        return 0;
    }

    public static boolean areTeammates(Object selfPlayer, Object otherPlayer) {
        if (selfPlayer == null || otherPlayer == null || selfPlayer == otherPlayer) return false;
        char c1 = getTeamColorCode(selfPlayer);
        char c2 = getTeamColorCode(otherPlayer);
        return (c1 != 0 && c1 == c2);
    }

    public static int mcColorCodeToRgb(char code, int fallbackRgb) {
        switch (Character.toLowerCase(code)) {
            case '0': return 0x111111;
            case '1': return 0x2563EB;
            case '2': return 0x16A34A;
            case '3': return 0x0891B2;
            case '4': return 0xDC2626;
            case '5': return 0x9333EA;
            case '6': return 0xF59E0B;
            case '7': return 0xCBD5E1;
            case '8': return 0x64748B;
            case '9': return 0x60A5FA;
            case 'a': return 0x4ADE80;
            case 'b': return 0x22D3EE;
            case 'c': return 0xF87171;
            case 'd': return 0xF472B6;
            case 'e': return 0xFACC15;
            case 'f': return 0xFFFFFF;
            default: return fallbackRgb;
        }
    }

    /** Returns fuse ticks (0..80) if entity is Primed TNT, else -1. */
    public static int getTntFuseTicks(Object ent) {
        if (ent == null || getEntityHealth(ent) >= 0.0F) return -1;
        if (cachedTntClass != null) {
            if (!cachedTntClass.isInstance(ent)) return -1;
            try { return cachedTntFuseField.getInt(ent); } catch (Throwable ignored) { return -1; }
        }
        double[] b = getEntityBounds(ent, 1.0F);
        if (b == null) return -1;
        // Vanilla 1.8.9 EntityTNTPrimed has exact width 0.98F, height 0.98F
        if (Math.abs(b[9] - 0.98D) > 0.02D || Math.abs(b[10] - 0.98D) > 0.02D) return -1;
        try {
            for (Field f : ent.getClass().getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) && f.getType() == int.class) {
                    f.setAccessible(true);
                    int v = f.getInt(ent);
                    if (v >= 0 && v <= 90) {
                        cachedTntClass = ent.getClass();
                        cachedTntFuseField = f;
                        return v;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return -1;
    }

    /** Returns exact world-space hit point [x, y, z] if ray segment hits a solid block, else null. */
    public static double[] raytraceBlock(Object world, double x0, double y0, double z0, double x1, double y1, double z1) {
        ensureRay(world);
        if (rayTraceMethod == null || vec3Ctor == null || world == null) return null;
        try {
            Object v0 = vec3Ctor.newInstance(x0, y0, z0);
            Object v1 = vec3Ctor.newInstance(x1, y1, z1);
            Object hit = rayTraceMethod.invoke(world, v0, v1, Boolean.FALSE, Boolean.TRUE, Boolean.FALSE);
            if (hit == null) return null;
            if (rayHitTypeField != null) {
                Object t = rayHitTypeField.get(hit);
                if (t instanceof Enum && ((Enum<?>) t).ordinal() == 0) return null;
            }
            if (rayHitVecField != null && vecXField != null) {
                Object hv = rayHitVecField.get(hit);
                if (hv != null) {
                    return new double[]{vecXField.getDouble(hv), vecYField.getDouble(hv), vecZField.getDouble(hv)};
                }
            }
            return new double[]{(x0 + x1) * 0.5D, (y0 + y1) * 0.5D, (z0 + z1) * 0.5D};
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void ensureRay(Object world) {
        if (raySearched || world == null) return;
        raySearched = true;
        try {
            for (Method m : world.getClass().getMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 5 && p[0] == p[1] && !p[0].isPrimitive() && !p[0].getName().startsWith("java.")
                        && p[2] == boolean.class && p[3] == boolean.class && p[4] == boolean.class
                        && m.getReturnType() != void.class) {
                    Constructor<?> ctor = p[0].getConstructor(double.class, double.class, double.class);
                    rayTraceMethod = m;
                    vec3Ctor = ctor;
                    Field[] vfs = p[0].getDeclaredFields();
                    int dc = 0;
                    for (Field vf : vfs) {
                        if (!Modifier.isStatic(vf.getModifiers()) && vf.getType() == double.class) {
                            vf.setAccessible(true);
                            if (dc == 0) vecXField = vf;
                            else if (dc == 1) vecYField = vf;
                            else if (dc == 2) vecZField = vf;
                            dc++;
                        }
                    }
                    for (Field f : m.getReturnType().getDeclaredFields()) {
                        if (f.getType().isEnum() && f.getType().getEnumConstants() != null && f.getType().getEnumConstants().length == 3) {
                            f.setAccessible(true);
                            rayHitTypeField = f;
                        } else if (f.getType() == p[0]) {
                            f.setAccessible(true);
                            rayHitVecField = f;
                        }
                    }
                    return;
                }
            }
        } catch (Throwable ignored) {}
    }

    private static Object readDataTrackerValue(Object ent, int dataId) {
        ensureEntityFields(ent);
        if (ent == null || dataTrackerField == null) return null;
        try {
            Object tracker = dataTrackerField.get(ent);
            if (tracker == null) return null;
            if (trackerMapField == null) {
                for (Field f : tracker.getClass().getDeclaredFields()) {
                    if (!Modifier.isStatic(f.getModifiers()) && Map.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        Object mv = f.get(tracker);
                        if (mv instanceof Map && !((Map<?, ?>) mv).isEmpty()) {
                            Object firstKey = ((Map<?, ?>) mv).keySet().iterator().next();
                            if (firstKey instanceof Integer) {
                                trackerMapField = f;
                                break;
                            }
                        }
                    }
                }
            }
            if (trackerMapField == null) return null;
            Map<?, ?> map = (Map<?, ?>) trackerMapField.get(tracker);
            if (map == null) return null;
            Object entry = map.get(Integer.valueOf(dataId));
            if (entry == null) return null;
            if (watchableValField == null) {
                for (Field ef : entry.getClass().getDeclaredFields()) {
                    if (!Modifier.isStatic(ef.getModifiers()) && ef.getType() == Object.class) {
                        ef.setAccessible(true);
                        watchableValField = ef;
                        break;
                    }
                }
            }
            return (watchableValField != null) ? watchableValField.get(entry) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void ensureEntityFields(Object sampleEntity) {
        if (entityFieldsSearched || sampleEntity == null) return;
        entityFieldsSearched = true;
        Class<?> cls = sampleEntity.getClass();
        Class<?> root = cls;
        while (cls != null && cls != Object.class && !cls.getName().startsWith("java.")) {
            root = cls;
            cls = cls.getSuperclass();
        }
        try {
            Field[] fields = root.getDeclaredFields();
            Field[] doubles = new Field[fields.length];
            int dCount = 0;

            for (int i = 0; i < fields.length; i++) {
                Field f = fields[i];
                if (Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true);
                if (f.getType() == double.class) {
                    doubles[dCount++] = f;
                } else if (f.getType() == float.class && widthField == null && i + 1 < fields.length) {
                    Field next = fields[i + 1];
                    if (!Modifier.isStatic(next.getModifiers()) && next.getType() == float.class) {
                        next.setAccessible(true);
                        float v1 = f.getFloat(sampleEntity);
                        float v2 = next.getFloat(sampleEntity);
                        if (v1 >= 0.50F && v1 <= 0.70F && v2 >= 1.50F && v2 <= 1.95F) {
                            widthField = f;
                            heightField = next;
                        }
                    }
                } else if (!f.getType().isPrimitive() && !f.getType().isArray() && !f.getType().getName().startsWith("java.")) {
                    Object obj = f.get(sampleEntity);
                    if (obj != null && dataTrackerField == null) {
                        for (Field df : obj.getClass().getDeclaredFields()) {
                            if (!Modifier.isStatic(df.getModifiers()) && Map.class.isAssignableFrom(df.getType())) {
                                df.setAccessible(true);
                                Object mv = df.get(obj);
                                if (mv instanceof Map && ((Map<?, ?>) mv).containsKey(Integer.valueOf(0))) {
                                    dataTrackerField = f;
                                    trackerMapField = df;
                                    break;
                                }
                            }
                        }
                    }
                }
            }
            if (dCount >= 9) {
                prevXField = doubles[0]; prevYField = doubles[1]; prevZField = doubles[2];
                curXField = doubles[3];  curYField = doubles[4];  curZField = doubles[5];
                motXField = doubles[6];  motYField = doubles[7];  motZField = doubles[8];
            }
        } catch (Throwable ignored) {}
    }

    // ---------- Shared 3D Drawing Helpers ----------

    public static void drawBoxWireframe3D(
            double x0, double y0, double z0,
            double x1, double y1, double z1,
            float lineWidth, int argb, boolean throughWalls
    ) {
        if (((argb >>> 24) & 0xFF) <= 2) return;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LINE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_LINE_SMOOTH);
            if (throughWalls) {
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL11.glDepthMask(false);
            } else {
                GL11.glEnable(GL11.GL_DEPTH_TEST);
            }
            GL11.glLineWidth(Math.max(1.0F, lineWidth));
            SlateGlState.setColor(argb);

            GL11.glBegin(GL11.GL_LINES);
            GL11.glVertex3d(x0, y0, z0); GL11.glVertex3d(x1, y0, z0);
            GL11.glVertex3d(x1, y0, z0); GL11.glVertex3d(x1, y0, z1);
            GL11.glVertex3d(x1, y0, z1); GL11.glVertex3d(x0, y0, z1);
            GL11.glVertex3d(x0, y0, z1); GL11.glVertex3d(x0, y0, z0);
            GL11.glVertex3d(x0, y1, z0); GL11.glVertex3d(x1, y1, z0);
            GL11.glVertex3d(x1, y1, z0); GL11.glVertex3d(x1, y1, z1);
            GL11.glVertex3d(x1, y1, z1); GL11.glVertex3d(x0, y1, z1);
            GL11.glVertex3d(x0, y1, z1); GL11.glVertex3d(x0, y1, z0);
            GL11.glVertex3d(x0, y0, z0); GL11.glVertex3d(x0, y1, z0);
            GL11.glVertex3d(x1, y0, z0); GL11.glVertex3d(x1, y1, z0);
            GL11.glVertex3d(x1, y0, z1); GL11.glVertex3d(x1, y1, z1);
            GL11.glVertex3d(x0, y0, z1); GL11.glVertex3d(x0, y1, z1);
            GL11.glEnd();
        } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopAttrib();
        }
    }

    public static void drawBoxFilled3D(
            double x0, double y0, double z0,
            double x1, double y1, double z1,
            int argb, boolean throughWalls
    ) {
        if (((argb >>> 24) & 0xFF) <= 2) return;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDepthMask(false);
            if (throughWalls) GL11.glDisable(GL11.GL_DEPTH_TEST);
            else GL11.glEnable(GL11.GL_DEPTH_TEST);

            SlateGlState.setColor(argb);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glVertex3d(x0, y0, z0); GL11.glVertex3d(x1, y0, z0); GL11.glVertex3d(x1, y0, z1); GL11.glVertex3d(x0, y0, z1);
            GL11.glVertex3d(x0, y1, z0); GL11.glVertex3d(x0, y1, z1); GL11.glVertex3d(x1, y1, z1); GL11.glVertex3d(x1, y1, z0);
            GL11.glVertex3d(x0, y0, z0); GL11.glVertex3d(x0, y1, z0); GL11.glVertex3d(x1, y1, z0); GL11.glVertex3d(x1, y0, z0);
            GL11.glVertex3d(x0, y0, z1); GL11.glVertex3d(x1, y0, z1); GL11.glVertex3d(x1, y1, z1); GL11.glVertex3d(x0, y1, z1);
            GL11.glVertex3d(x0, y0, z0); GL11.glVertex3d(x0, y0, z1); GL11.glVertex3d(x0, y1, z1); GL11.glVertex3d(x0, y1, z0);
            GL11.glVertex3d(x1, y0, z0); GL11.glVertex3d(x1, y1, z0); GL11.glVertex3d(x1, y1, z1); GL11.glVertex3d(x1, y0, z1);
            GL11.glEnd();
        } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopAttrib();
        }
    }

    public static void drawBoxGlow3D(
            double x0, double y0, double z0,
            double x1, double y1, double z1,
            int rgb, int layers, int opacityPct, boolean throughWalls
    ) {
        if (opacityPct <= 0 || layers <= 0) return;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            GL11.glDepthMask(false);
            if (throughWalls) GL11.glDisable(GL11.GL_DEPTH_TEST);
            else GL11.glEnable(GL11.GL_DEPTH_TEST);

            float baseA = (opacityPct / 100.0F) * 0.22F;
            for (int i = 1; i <= layers; i++) {
                double pad = i * 0.032D;
                float a = baseA / i;
                int argb = (Math.min(255, Math.round(a * 255.0F)) << 24) | (rgb & 0xFFFFFF);
                SlateGlState.setColor(argb);
                double px0 = x0 - pad, py0 = y0 - pad * 0.5D, pz0 = z0 - pad;
                double px1 = x1 + pad, py1 = y1 + pad * 0.5D, pz1 = z1 + pad;
                GL11.glBegin(GL11.GL_QUADS);
                GL11.glVertex3d(px0, py0, pz0); GL11.glVertex3d(px0, py1, pz0); GL11.glVertex3d(px1, py1, pz0); GL11.glVertex3d(px1, py0, pz0);
                GL11.glVertex3d(px0, py0, pz1); GL11.glVertex3d(px1, py0, pz1); GL11.glVertex3d(px1, py1, pz1); GL11.glVertex3d(px0, py1, pz1);
                GL11.glVertex3d(px0, py0, pz0); GL11.glVertex3d(px0, py0, pz1); GL11.glVertex3d(px0, py1, pz1); GL11.glVertex3d(px0, py1, pz0);
                GL11.glVertex3d(px1, py0, pz0); GL11.glVertex3d(px1, py1, pz0); GL11.glVertex3d(px1, py1, pz1); GL11.glVertex3d(px1, py0, pz1);
                GL11.glEnd();
            }
        } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopAttrib();
        }
    }
}
