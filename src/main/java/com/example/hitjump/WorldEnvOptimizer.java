package com.example.hitjump;

import net.minecraft.client.Minecraft;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

public class WorldEnvOptimizer {
    private static boolean worldFieldsSearched = false;
    private static Field worldInfoField = null;
    private static Field worldTimeField = null;
    private static Field rainingField = null;
    private static Field thunderingField = null;
    private static Field rainStrengthField = null;
    private static Field thunderStrengthField = null;
    private static Method setWorldTimeMethod = null;

    private static boolean optsSearched = false;
    private static Field optsField = null;
    private static Field gammaField = null;
    private static float savedVanillaGamma = 1.0F;
    private static boolean gammaOverridden = false;

    private static boolean particleHelperSearched = false;
    private static Object effectRendererObj = null;
    private static Method spawnParticleMethod = null;

    private static long lastAlwaysParticleMs = 0L;

    public static void onRenderTick(Minecraft client) {
        if (client == null || client.world == null) return;
        HitJumpConfig c = HitJumpConfig.getInstance();

        syncGamma(client, c);
        syncTimeAndWeather(client, c);
        emitAlwaysParticles(client, c);
    }
	public static void onClientTick(Minecraft client) {
        onRenderTick(client);
    }

    public static void onMeleeHitFeedback(Minecraft client, Object targetEntity) {
        if (client == null || client.world == null || client.player == null) return;
        HitJumpConfig c = HitJumpConfig.getInstance();
        if (!c.particleOptEnabled) return;

        HitJumpMod.ensureEntityMotionFields(client.player);
        if (HitJumpMod.entityXField == null || HitJumpMod.entityYField == null || HitJumpMod.entityZField == null) return;

        try {
            double tx, ty, tz;
            if (targetEntity != null) {
                HitJumpMod.ensureEntityMotionFields(targetEntity);
                tx = HitJumpMod.entityXField.getDouble(targetEntity);
                ty = HitJumpMod.entityYField.getDouble(targetEntity) + 0.9D;
                tz = HitJumpMod.entityZField.getDouble(targetEntity);
            } else {
                tx = HitJumpMod.entityXField.getDouble(client.player);
                ty = HitJumpMod.entityYField.getDouble(client.player) + 1.1D;
                tz = HitJumpMod.entityZField.getDouble(client.player);
            }

            if (c.critAlwaysShow && c.critParticleAmount > 0) {
                int count = Math.min(24, Math.max(1, c.critParticleAmount / 25));
                spawnParticles(client, 9, tx, ty, tz, count); // crit
            }
            if (c.sharpAlwaysShow && c.sharpParticleAmount > 0) {
                int count = Math.min(24, Math.max(1, c.sharpParticleAmount / 25));
                spawnParticles(client, 10, tx, ty, tz, count); // magicCrit (sharpness)
            }
        } catch (Throwable ignored) {
        }
    }

    private static void emitAlwaysParticles(Minecraft client, HitJumpConfig c) {
        if (!c.particleOptEnabled) return;
        if (!c.critAlwaysShow && !c.sharpAlwaysShow) return;
        long now = System.currentTimeMillis();
        if (now - lastAlwaysParticleMs < 140L) return;
        if (HitJumpMod.getHurtTime(client.player) <= 0 && !isSwinging(client.player)) return;

        lastAlwaysParticleMs = now;
        onMeleeHitFeedback(client, null);
    }

    private static boolean isSwinging(Object player) {
        if (player == null) return false;
        try {
            for (Field f : player.getClass().getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) && f.getType() == boolean.class) {
                    f.setAccessible(true);
                    if (f.getBoolean(player)) {
                        for (Field fi : player.getClass().getDeclaredFields()) {
                            if (!Modifier.isStatic(fi.getModifiers()) && fi.getType() == int.class) {
                                fi.setAccessible(true);
                                int v = fi.getInt(player);
                                if (v > 0 && v < 8) return true;
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static void spawnParticles(Minecraft client, int id, double x, double y, double z, int count) {
        ensureParticleSpawner(client);
        if (effectRendererObj == null || spawnParticleMethod == null) return;
        try {
            for (int i = 0; i < count; i++) {
                double ox = (Math.random() - 0.5D) * 0.7D;
                double oy = (Math.random() - 0.3D) * 0.7D;
                double oz = (Math.random() - 0.5D) * 0.7D;
                spawnParticleMethod.invoke(effectRendererObj, id, x + ox, y + oy, z + oz, ox * 0.25D, oy * 0.25D + 0.08D, oz * 0.25D, new int[0]);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void ensureParticleSpawner(Minecraft client) {
        if (particleHelperSearched || client == null) return;
        particleHelperSearched = true;
        try {
            for (Field f : client.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive() || isSkippable(f.getType())) continue;
                f.setAccessible(true);
                Object val = f.get(client);
                if (val == null || val.getClass().isArray()) continue;
                for (Method m : val.getClass().getMethods()) {
                    Class<?>[] p = m.getParameterTypes();
                    if (p.length == 8 && p[0] == int.class
                            && p[1] == double.class && p[2] == double.class && p[3] == double.class
                            && p[4] == double.class && p[5] == double.class && p[6] == double.class
                            && p[7].isArray() && p[7].getComponentType() == int.class) {
                        effectRendererObj = val;
                        spawnParticleMethod = m;
                        return;
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void syncGamma(Minecraft client, HitJumpConfig c) {
        ensureOpts(client);
        if (optsField == null || gammaField == null) return;
        try {
            Object opts = optsField.get(client);
            if (opts == null) return;
            if (c.nightVisionEnabled) {
                if (!gammaOverridden) {
                    savedVanillaGamma = gammaField.getFloat(opts);
                    gammaOverridden = true;
                }
                gammaField.setFloat(opts, 15.0F);
            } else if (gammaOverridden) {
                gammaField.setFloat(opts, savedVanillaGamma);
                gammaOverridden = false;
            }
        } catch (Throwable ignored) {}
    }

    private static void syncTimeAndWeather(Minecraft client, HitJumpConfig c) {
        ensureWorldFields(client.world);
        try {
            if (c.timeChangerEnabled) {
                if (setWorldTimeMethod != null) {
                    setWorldTimeMethod.invoke(client.world, (long) c.customTimeTicks);
                } else if (worldTimeField != null) {
                    worldTimeField.setLong(client.world, (long) c.customTimeTicks);
                }
            }

            if (c.weatherMode > 0 && worldInfoField != null) {
                Object info = worldInfoField.get(client.world);
                if (info != null) {
                    ensureWeatherInfoFields(info);
                    // weatherMode: 1=Clear, 2=Rain, 3=Thunder, 4=Snow (cold/snow rain state)
                    boolean wet = (c.weatherMode >= 2);
                    boolean storm = (c.weatherMode == 3);
                    if (rainingField != null) rainingField.setBoolean(info, wet);
                    if (thunderingField != null) thunderingField.setBoolean(info, storm);
                    if (rainStrengthField != null) rainStrengthField.setFloat(client.world, wet ? 1.0F : 0.0F);
                    if (thunderStrengthField != null) thunderStrengthField.setFloat(client.world, storm ? 1.0F : 0.0F);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void ensureWorldFields(Object world) {
        if (worldFieldsSearched || world == null) return;
        worldFieldsSearched = true;
        try {
            for (Method m : world.getClass().getMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 1 && p[0] == long.class && m.getReturnType() == void.class) {
                    String mn = m.getName().toLowerCase();
                    if (mn.contains("time") || mn.equals("b") || mn.equals("setworldtime")) {
                        setWorldTimeMethod = m;
                        break;
                    }
                }
            }
            Class<?> wc = world.getClass();
            while (wc != null && wc != Object.class && !isSkippable(wc)) {
                for (Field f : wc.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers())) continue;
                    if (f.getType() == float.class && !Modifier.isFinal(f.getModifiers())) {
                        f.setAccessible(true);
                        if (rainStrengthField == null) rainStrengthField = f;
                        else if (thunderStrengthField == null) thunderStrengthField = f;
                    } else if (!f.getType().isPrimitive() && !f.getType().isArray() && !isSkippable(f.getType())) {
                        String tn = f.getType().getName().toLowerCase();
                        if (tn.contains("worldinfo") || tn.contains("derivedworldinfo")) {
                            f.setAccessible(true);
                            worldInfoField = f;
                        }
                    }
                }
                wc = wc.getSuperclass();
            }
        } catch (Throwable ignored) {}
    }

    private static void ensureWeatherInfoFields(Object info) {
        if (rainingField != null || info == null) return;
        try {
            for (Field f : info.getClass().getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) && f.getType() == boolean.class) {
                    f.setAccessible(true);
                    if (rainingField == null) rainingField = f;
                    else if (thunderingField == null) {
                        thunderingField = f;
                        return;
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void ensureOpts(Minecraft client) {
        if (optsSearched || client == null) return;
        optsSearched = true;
        try {
            for (Field f : client.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive() || isSkippable(f.getType())) continue;
                f.setAccessible(true);
                Object obj = f.get(client);
                if (obj == null || obj.getClass().isArray()) continue;
                for (Field of : obj.getClass().getDeclaredFields()) {
                    if (!Modifier.isStatic(of.getModifiers()) && of.getType() == float.class) {
                        of.setAccessible(true);
                        float v = of.getFloat(obj);
                        if (v >= 0.0F && v <= 2.0F && Math.abs(v - 1.0F) < 0.5F) {
                            optsField = f;
                            gammaField = of;
                            return;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static boolean isSkippable(Class<?> cls) {
        if (cls == null) return true;
        String n = cls.getName();
        return n.startsWith("java.") || n.startsWith("javax.") || n.startsWith("jdk.") || n.startsWith("sun.")
                || n.startsWith("com.google.") || n.startsWith("org.apache.") || n.startsWith("io.netty.")
                || n.startsWith("it.unimi.") || n.startsWith("org.lwjgl.") || n.startsWith("org.slf4j.");
    }
}
