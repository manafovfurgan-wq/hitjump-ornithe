package com.slate.module.hud;

import com.slate.core.Setting;
import com.slate.core.SlateGlState;
import com.slate.hud.HudModule;
import com.slate.ui.SlateGuiHelper;
import net.minecraft.client.Minecraft;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class PotionHudModule extends HudModule {
    public final Setting.BoolSetting ultraSubtleBg = register(new Setting.BoolSetting(
            "low_opacity_bg", "Low-Opacity Background", "Makes the Potion HUD background extra light/transparent for minimal clutter.",
            "HUD", true
    ));
    public final Setting.ModeSetting alignment = register(new Setting.ModeSetting(
            "align", "Alignment", "Align potion rows to the Left or Right edge.",
            "Visual", 0, "Left-Aligned", "Right-Aligned"
    ));
    public final Setting.BoolSetting lowTimeBlink = register(new Setting.BoolSetting(
            "blink", "Low-Time Blink (<10s)", "Blinks potion duration text when less than 10 seconds remain.",
            "Animation", true
    ));
    public final Setting.BoolSetting hideInfinite = register(new Setting.BoolSetting(
            "hide_inf", "Hide Infinite Effects", "Hides permanent/infinite duration potion effects (e.g. lobby buffs).",
            "General", true
    ));

    private boolean potionFieldsSearched = false;
    private Field activePotionsMapField = null;
    private Field peIdField = null, peDurationField = null, peAmpField = null;

    public PotionHudModule() {
        super(
                "hud_potions",
                "Potion Effects",
                "Clean active potion effects HUD with Low-Opacity BG toggle and <10s blink.",
                "ON: Displays your active Minecraft potion effects and remaining timers with customizable alignment, <10s low-time warning blink, Hide Infinite Effects, and a dedicated Low-Opacity Background toggle.",
                8, 145
        );
    }

    @Override
    protected int[] renderContent(Minecraft client, Object tr, boolean previewMode) {
        List<String[]> rows = readActivePotions(client);
        if (rows.isEmpty() && previewMode) {
            rows.add(new String[]{"Speed II", "0:42", "74D7FF"});
            rows.add(new String[]{"Invisibility", "0:18", "CBD5E1"});
            rows.add(new String[]{"Jump Boost V", "0:07", "4ADE80"});
        }
        if (rows.isEmpty()) return new int[]{86, 16};

        int maxW = 0;
        for (int i = 0; i < rows.size(); i++) {
            String full = rows.get(i)[0] + " " + rows.get(i)[1];
            maxW = Math.max(maxW, SlateGuiHelper.textWidth(tr, full));
        }
        int w = maxW + 14;
        int rowH = 12;
        int h = rows.size() * rowH + 6;

        if (ultraSubtleBg.get()) {
            if (showBackground.get()) {
                SlateGlState.drawRoundedRect(0, 0, w, h, cornerRadius.get(), 0x1AFFFFFF);
                SlateGlState.drawRoundedOutline(0, 0, w, h, cornerRadius.get(), 1.0F, 0x2AFFFFFF);
            }
        } else {
            drawStyledPanel(w, h);
        }

        boolean rightAlign = (alignment.getIndex() == 1);
        boolean blinkOff = lowTimeBlink.get() && ((System.currentTimeMillis() / 320L) % 2L == 0L);

        int cy = 4;
        for (int i = 0; i < rows.size(); i++) {
            String name = rows.get(i)[0];
            String time = rows.get(i)[1];
            int dotRgb = Integer.parseInt(rows.get(i)[2], 16);
            boolean low = isUnderTenSeconds(time);

            String line = name + " " + time;
            int lw = SlateGuiHelper.textWidth(tr, line);
            float tx = rightAlign ? (w - lw - 6.0F) : 8.0F;

            // Small color accent bar
            double barX = rightAlign ? (w - 4.0D) : 3.0D;
            SlateGlState.drawRoundedRect(barX, cy + 1, 2.0D, 7.0D, 1.0D, 0xEE000000 | dotRgb);

            int txtCol = (low && blinkOff) ? 0xFFF87171 : textColor.resolveArgb(i * 0.12F);
            SlateGuiHelper.drawText(tr, line, tx, cy, txtCol, textShadow.get());
            cy += rowH;
        }
        return new int[]{w, h};
    }

    private List<String[]> readActivePotions(Minecraft mc) {
        List<String[]> out = new ArrayList<String[]>();
        if (mc == null || mc.player == null) return out;
        ensurePotionMap(mc.player);
        if (activePotionsMapField == null) return out;
        try {
            Object raw = activePotionsMapField.get(mc.player);
            if (!(raw instanceof Map)) return out;
            Map<?, ?> map = (Map<?, ?>) raw;
            for (Object val : map.values()) {
                if (val == null) continue;
                ensureEffectFields(val);
                if (peIdField == null || peDurationField == null || peAmpField == null) continue;
                int id = peIdField.getInt(val);
                int dur = peDurationField.getInt(val);
                int amp = peAmpField.getInt(val);
                if (hideInfinite.get() && dur > 30000) continue;

                String name = potionName(id) + (amp > 0 ? (" " + roman(amp + 1)) : "");
                String time = formatDuration(dur);
                String hex = potionHex(id);
                out.add(new String[]{name, time, hex});
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private void ensurePotionMap(Object player) {
        if (potionFieldsSearched || player == null) return;
        potionFieldsSearched = true;
        Class<?> c = player.getClass();
        while (c != null && c != Object.class && !c.getName().startsWith("java.")) {
            for (Field f : c.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) && Map.class.isAssignableFrom(f.getType())) {
                    String fn = f.getName().toLowerCase();
                    if (fn.contains("potion") || fn.contains("effect") || activePotionsMapField == null) {
                        f.setAccessible(true);
                        activePotionsMapField = f;
                        if (fn.contains("potion") || fn.contains("effect")) return;
                    }
                }
            }
            c = c.getSuperclass();
        }
    }

    private void ensureEffectFields(Object effectObj) {
        if (peIdField != null || effectObj == null) return;
        int count = 0;
        for (Field f : effectObj.getClass().getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers()) && f.getType() == int.class) {
                f.setAccessible(true);
                if (count == 0) peIdField = f;
                else if (count == 1) peDurationField = f;
                else if (count == 2) peAmpField = f;
                count++;
                if (count >= 3) return;
            }
        }
    }

    private static boolean isUnderTenSeconds(String mmss) {
        return mmss != null && mmss.startsWith("0:0");
    }

    private static String formatDuration(int ticks) {
        int sec = Math.max(0, ticks / 20);
        int m = sec / 60;
        int s = sec % 60;
        return m + ":" + (s < 10 ? ("0" + s) : String.valueOf(s));
    }

    private static String roman(int n) {
        if (n == 2) return "II";
        if (n == 3) return "III";
        if (n == 4) return "IV";
        if (n == 5) return "V";
        return String.valueOf(n);
    }

    private static String potionName(int id) {
        switch (id) {
            case 1: return "Speed";
            case 2: return "Slowness";
            case 3: return "Haste";
            case 4: return "Fatigue";
            case 5: return "Strength";
            case 8: return "Jump Boost";
            case 10: return "Regen";
            case 11: return "Resistance";
            case 12: return "Fire Res";
            case 13: return "Water Br.";
            case 14: return "Invisibility";
            case 15: return "Blindness";
            case 16: return "Night Vis";
            case 18: return "Weakness";
            case 19: return "Poison";
            case 20: return "Wither";
            case 22: return "Absorption";
            default: return "Effect " + id;
        }
    }

    private static String potionHex(int id) {
        switch (id) {
            case 1: return "74D7FF";
            case 5: return "F87171";
            case 8: return "4ADE80";
            case 10: return "F472B6";
            case 14: return "CBD5E1";
            case 22: return "FACC15";
            default: return "2DD4BF";
        }
    }
}
