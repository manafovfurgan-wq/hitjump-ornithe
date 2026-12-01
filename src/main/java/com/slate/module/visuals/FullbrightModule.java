package com.slate.module.visuals;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlateHooks;
import net.minecraft.client.Minecraft;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

public class FullbrightModule extends Module {
    public final Setting.NumberSetting targetGamma = register(new Setting.NumberSetting(
            "gamma", "Brightness Level", "Target gamma value (10.0 - 12.0 is fully bright with zero lightmap flicker).",
            "Visual", 2.0D, 14.0D, 11.0D, 0.5D, "x"
    ));
    public final Setting.BoolSetting smoothFade = register(new Setting.BoolSetting(
            "fade", "Smooth Fade", "Smoothly fades brightness in/out when toggling instead of snapping.",
            "Animation", true
    ));

    private boolean optionsSearched = false;
    private Field mcOptionsField = null;
    private Field gammaFloatField = null;
    private Method setFloatOptionMethod = null;
    private Method getFloatOptionMethod = null;
    private Object gammaEnumConst = null;

    private float savedVanillaGamma = 1.0F;
    private boolean gammaCaptured = false;
    private float currentAppliedGamma = 1.0F;

    public FullbrightModule() {
        super(
                "fullbright",
                "Fullbright",
                Category.VISUALS,
                "Flicker-free full world brightness using safe gamma locking.",
                "ON: Locks Minecraft's exact gamma setting (located via the unobfuscated 'options.gamma' key) to full brightness without modifying world lightmaps or spamming writes each frame, completely eliminating chunk/world flicker.\n" +
                "OFF: Smoothly restores your exact original vanilla brightness."
        );
    }

    @Override
    public void onClientTick(Minecraft client) {
        if (client == null) return;
        ensureGammaHandles(client);
        Object opts = getOptionsObject(client);
        if (opts == null) return;

        if (!gammaCaptured) {
            float existing = readGamma(opts);
            if (existing >= 0.0F && existing <= 2.5F) {
                savedVanillaGamma = existing;
            }
            currentAppliedGamma = savedVanillaGamma;
            gammaCaptured = true;
        }

        float goal = targetGamma.getFloat();
        SlateHooks.fullbrightActive = true;
        SlateHooks.fullbrightGamma = goal;

        if (smoothFade.get()) {
            currentAppliedGamma += (goal - currentAppliedGamma) * 0.25F;
            if (Math.abs(goal - currentAppliedGamma) < 0.05F) currentAppliedGamma = goal;
        } else {
            currentAppliedGamma = goal;
        }

        // Only write when changed so Minecraft never triggers redundant lightmap churn
        if (Math.abs(readGamma(opts) - currentAppliedGamma) > 0.02F) {
            writeGamma(opts, currentAppliedGamma);
        }
    }

    @Override
    public void onDisable() {
        SlateHooks.fullbrightActive = false;
        Minecraft client = com.slate.core.SlateRenderBridge.cachedClient;
        if (client != null && gammaCaptured) {
            Object opts = getOptionsObject(client);
            if (opts != null) {
                writeGamma(opts, savedVanillaGamma);
            }
            currentAppliedGamma = savedVanillaGamma;
        }
    }

    private Object getOptionsObject(Minecraft mc) {
        if (mcOptionsField == null || mc == null) return null;
        try { return mcOptionsField.get(mc); } catch (Throwable ignored) { return null; }
    }

    private float readGamma(Object opts) {
        try {
            if (gammaFloatField != null) return gammaFloatField.getFloat(opts);
            if (getFloatOptionMethod != null && gammaEnumConst != null) {
                Object v = getFloatOptionMethod.invoke(opts, gammaEnumConst);
                if (v instanceof Float) return ((Float) v).floatValue();
            }
        } catch (Throwable ignored) {}
        return 1.0F;
    }

    private void writeGamma(Object opts, float val) {
        try {
            if (gammaFloatField != null) {
                gammaFloatField.setFloat(opts, val);
                return;
            }
            if (setFloatOptionMethod != null && gammaEnumConst != null) {
                setFloatOptionMethod.invoke(opts, gammaEnumConst, Float.valueOf(val));
            }
        } catch (Throwable ignored) {}
    }

    private void ensureGammaHandles(Minecraft mc) {
        if (optionsSearched || mc == null) return;
        optionsSearched = true;
        try {
            for (Field f : mc.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                String tn = f.getType().getName();
                if (tn.startsWith("java.") || tn.startsWith("org.") || tn.startsWith("com.google.")) continue;
                f.setAccessible(true);
                Object opts = f.get(mc);
                if (opts == null) continue;

                // Look for inner Option enum containing "options.gamma" (never obfuscated!)
                Class<?>[] declared = opts.getClass().getDeclaredClasses();
                Class<?> optEnumClass = null;
                Object foundGammaConst = null;
                for (Class<?> dc : declared) {
                    if (!dc.isEnum()) continue;
                    Object[] constants = dc.getEnumConstants();
                    if (constants == null || constants.length < 10) continue;
                    for (Object c : constants) {
                        for (Field ef : dc.getDeclaredFields()) {
                            if (!Modifier.isStatic(ef.getModifiers()) && ef.getType() == String.class) {
                                ef.setAccessible(true);
                                Object sv = ef.get(c);
                                if ("options.gamma".equals(sv)) {
                                    optEnumClass = dc;
                                    foundGammaConst = c;
                                    break;
                                }
                            }
                        }
                        if (foundGammaConst != null) break;
                    }
                    if (foundGammaConst != null) break;
                }

                if (optEnumClass == null || foundGammaConst == null) continue;
                mcOptionsField = f;
                gammaEnumConst = foundGammaConst;

                for (Method m : opts.getClass().getMethods()) {
                    Class<?>[] p = m.getParameterTypes();
                    if (p.length == 2 && p[0] == optEnumClass && p[1] == float.class && m.getReturnType() == void.class) {
                        setFloatOptionMethod = m;
                    } else if (p.length == 1 && p[0] == optEnumClass && m.getReturnType() == float.class) {
                        getFloatOptionMethod = m;
                    }
                }

                // Probe which exact float field corresponds to GAMMA so direct reads/writes never fail
                if (setFloatOptionMethod != null && getFloatOptionMethod != null) {
                    float orig = ((Float) getFloatOptionMethod.invoke(opts, gammaEnumConst)).floatValue();
                    float probe = orig + 0.00317F;
                    setFloatOptionMethod.invoke(opts, gammaEnumConst, Float.valueOf(probe));
                    for (Field of : opts.getClass().getDeclaredFields()) {
                        if (!Modifier.isStatic(of.getModifiers()) && of.getType() == float.class) {
                            of.setAccessible(true);
                            if (Math.abs(of.getFloat(opts) - probe) < 0.0001F) {
                                gammaFloatField = of;
                                break;
                            }
                        }
                    }
                    setFloatOptionMethod.invoke(opts, gammaEnumConst, Float.valueOf(orig));
                }
                return;
            }
        } catch (Throwable ignored) {}
    }
}
