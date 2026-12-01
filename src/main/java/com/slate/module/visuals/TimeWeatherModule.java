package com.slate.module.visuals;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlateGlState;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

public class TimeWeatherModule extends Module {
    public final Setting.BoolSetting timeEnabled = register(new Setting.BoolSetting(
            "time_on", "Client Time Lock", "Overrides the visible time of day locally.",
            "Visual", true
    ));
    public final Setting.ModeSetting timePreset = register(new Setting.ModeSetting(
            "time_preset", "Time Preset", "Quick sky presets or Exact Slider.",
            "Visual", 1, "Day", "Sunset", "Midnight", "Dawn", "Custom Slider"
    ));
    public final Setting.NumberSetting exactTime = register(new Setting.NumberSetting(
            "exact_time", "Exact Time", "Exact Minecraft tick time (0-24000) when using Custom Slider.",
            "Visual", 0.0D, 24000.0D, 18000.0D, 250.0D, "t"
    ));
    public final Setting.ModeSetting weatherMode = register(new Setting.ModeSetting(
            "weather", "Weather Mode", "Client weather override. All-Biome Snow works even on Bedwars void maps.",
            "Visual", 1, "Server Default", "Clear", "Rain", "Thunder", "All-Biome Snow"
    ));
    public final Setting.NumberSetting snowDensity = register(new Setting.NumberSetting(
            "snow_density", "Snow Density", "Number of falling snowflakes rendered around you in Snow mode.",
            "Visual", 40.0D, 260.0D, 130.0D, 10.0D, ""
    ));
    public final Setting.ColorSetting snowColor = register(new Setting.ColorSetting(
            "snow_color", "Snow Color", "Color and opacity of falling snow in All-Biome Snow mode.",
            "Visual", 0xFFFFFF, 82, false
    ));

    private boolean worldSearched = false;
    private Method setWorldTimeMethod = null;
    private Field prevRainField = null, curRainField = null;
    private Field prevThunderField = null, curThunderField = null;

    // Deterministic snowflake offsets for smooth zero-allocation rendering
    private static final int MAX_FLAKES = 260;
    private static final double[] FLAKE_X = new double[MAX_FLAKES];
    private static final double[] FLAKE_Y = new double[MAX_FLAKES];
    private static final double[] FLAKE_Z = new double[MAX_FLAKES];
    private static final double[] FLAKE_SPEED = new double[MAX_FLAKES];

    static {
        long seed = 918273645L;
        for (int i = 0; i < MAX_FLAKES; i++) {
            seed = (seed * 6364136223846793005L + 1442695040888963407L);
            FLAKE_X[i] = (((seed >>> 33) & 0xFFFF) / 65535.0D - 0.5D) * 28.0D;
            seed = (seed * 6364136223846793005L + 1442695040888963407L);
            FLAKE_Y[i] = (((seed >>> 33) & 0xFFFF) / 65535.0D) * 18.0D;
            seed = (seed * 6364136223846793005L + 1442695040888963407L);
            FLAKE_Z[i] = (((seed >>> 33) & 0xFFFF) / 65535.0D - 0.5D) * 28.0D;
            seed = (seed * 6364136223846793005L + 1442695040888963407L);
            FLAKE_SPEED[i] = 1.6D + (((seed >>> 33) & 0xFFFF) / 65535.0D) * 1.4D;
        }
    }

    public TimeWeatherModule() {
        super(
                "time_weather",
                "Time & Weather",
                Category.VISUALS,
                "Flicker-free client time lock and weather changer with All-Biome Snow.",
                "ON: Overrides client sky time cleanly and locks all 4 vanilla weather interpolation floats together (eliminating rain/sky flicker).\n" +
                "All-Biome Snow clears ugly vanilla rain while rendering lightweight client-side 3D falling snow around you in every biome and Bedwars map."
        );
    }

    @Override
    public void onClientTick(Minecraft client) {
        if (client == null || client.world == null) return;
        ensureWorldHandles(client.world);

        if (timeEnabled.get() && setWorldTimeMethod != null) {
            try {
                setWorldTimeMethod.invoke(client.world, Long.valueOf(resolveTargetTicks()));
            } catch (Throwable ignored) {}
        }

        int wm = weatherMode.getIndex();
        if (wm > 0 && prevRainField != null && curRainField != null) {
            try {
                // For Clear (1) and All-Biome Snow (4), keep vanilla rain strength at 0 so rain never flickers
                float rainVal = (wm == 2 || wm == 3) ? 1.0F : 0.0F;
                float thunderVal = (wm == 3) ? 1.0F : 0.0F;
                prevRainField.setFloat(client.world, rainVal);
                curRainField.setFloat(client.world, rainVal);
                if (prevThunderField != null && curThunderField != null) {
                    prevThunderField.setFloat(client.world, thunderVal);
                    curThunderField.setFloat(client.world, thunderVal);
                }
            } catch (Throwable ignored) {}
        }
    }

    @Override
    public void onRender3D(Minecraft client, float tickDelta, double camX, double camY, double camZ) {
        if (!isEnabled() || weatherMode.getIndex() != 4) return;
        int count = Math.min(MAX_FLAKES, snowDensity.getInt());
        int argb = snowColor.resolveArgb(0.0F);
        if (((argb >>> 24) & 0xFF) <= 2) return;

        double timeSec = (System.currentTimeMillis() % 120000L) / 1000.0D;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_POINT_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glEnable(GL11.GL_POINT_SMOOTH);
            GL11.glPointSize(3.2F);
            SlateGlState.setColor(argb);

            GL11.glBegin(GL11.GL_POINTS);
            for (int i = 0; i < count; i++) {
                double fall = (FLAKE_Y[i] - timeSec * FLAKE_SPEED[i]) % 18.0D;
                if (fall < 0.0D) fall += 18.0D;
                double ry = fall - 4.0D;
                double rx = FLAKE_X[i] + Math.sin(timeSec * 0.9D + i) * 0.45D;
                double rz = FLAKE_Z[i] + Math.cos(timeSec * 0.8D + i) * 0.45D;
                GL11.glVertex3d(rx, ry, rz);
            }
            GL11.glEnd();
        } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopAttrib();
        }
    }

    private long resolveTargetTicks() {
        switch (timePreset.getIndex()) {
            case 0: return 6000L;  // Day
            case 1: return 12650L; // Sunset
            case 2: return 18000L; // Midnight
            case 3: return 23000L; // Dawn
            default: return Math.round(exactTime.get());
        }
    }

    private void ensureWorldHandles(Object world) {
        if (worldSearched || world == null) return;
        worldSearched = true;
        try {
            // Find setTimeOfDay / setWorldTime(long)
            for (Method m : world.getClass().getMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 1 && p[0] == long.class && m.getReturnType() == void.class) {
                    String n = m.getName().toLowerCase();
                    if (n.contains("time") || n.equals("b") || n.equals("settimeofday")) {
                        setWorldTimeMethod = m;
                        break;
                    }
                }
            }
            // In 1.8.9 World, prevRainingStrength, rainingStrength, prevThunderingStrength, thunderingStrength are 4 consecutive floats
            Class<?> wc = world.getClass();
            while (wc != null && wc != Object.class && !wc.getName().startsWith("java.")) {
                Field[] fs = wc.getDeclaredFields();
                for (int i = 0; i <= fs.length - 4; i++) {
                    if (!Modifier.isStatic(fs[i].getModifiers()) && fs[i].getType() == float.class
                            && !Modifier.isStatic(fs[i + 1].getModifiers()) && fs[i + 1].getType() == float.class
                            && !Modifier.isStatic(fs[i + 2].getModifiers()) && fs[i + 2].getType() == float.class
                            && !Modifier.isStatic(fs[i + 3].getModifiers()) && fs[i + 3].getType() == float.class) {
                        fs[i].setAccessible(true);
                        fs[i + 1].setAccessible(true);
                        fs[i + 2].setAccessible(true);
                        fs[i + 3].setAccessible(true);
                        prevRainField = fs[i];
                        curRainField = fs[i + 1];
                        prevThunderField = fs[i + 2];
                        curThunderField = fs[i + 3];
                        return;
                    }
                }
                wc = wc.getSuperclass();
            }
        } catch (Throwable ignored) {}
    }
}
