package com.slate.module.hud;

import com.slate.core.Setting;
import com.slate.core.SlateHooks;
import com.slate.hud.HudModule;
import com.slate.manager.LocalNicker;
import com.slate.ui.SlateGuiHelper;
import net.minecraft.client.Minecraft;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class ScoreboardModule extends HudModule {
    public final Setting.BoolSetting hideVanilla = register(new Setting.BoolSetting(
            "hide_vanilla", "Hide Vanilla Scoreboard", "Signals the renderer to hide Minecraft's default sidebar scoreboard.",
            "General", true
    ));
    public final Setting.BoolSetting hideRedNumbers = register(new Setting.BoolSetting(
            "hide_numbers", "Hide Red Numbers", "Removes the cluttering red score numbers on the right side.",
            "Visual", true
    ));
    public final Setting.TextSetting findText = register(new Setting.TextSetting(
            "find_text", "Find Text", "Server IP or text to replace on the scoreboard (e.g. hypixel.net).",
            "General", "", 32
    ));
    public final Setting.TextSetting replaceText = register(new Setting.TextSetting(
            "replace_text", "Replace With", "Custom replacement text (e.g. slate.gg).",
            "General", "slate.gg", 32
    ));

    public ScoreboardModule() {
        super(
                "hud_scoreboard",
                "Custom Scoreboard",
                "Editable modern scoreboard with Hide Vanilla, Hide Red Numbers, and Find/Replace text.",
                "ON: Replaces Minecraft's vanilla sidebar with a sleek Slate.gg HUD card that supports hiding red score numbers, Find & Replace text (great for hiding server IPs in recordings), Local Nicker sanitization, and full drag/resize positioning.",
                360, 120
        );
    }

    @Override
    public void onClientTick(Minecraft client) {
        SlateHooks.hideVanillaScoreboard = isEnabled() && hideVanilla.get();
    }

    @Override
    public void onDisable() {
        SlateHooks.hideVanillaScoreboard = false;
    }

    @Override
    protected int[] renderContent(Minecraft client, Object tr, boolean previewMode) {
        List<String> lines = readScoreboardLines(client);
        String title = "";

        if (!lines.isEmpty()) {
            title = lines.remove(0);
        } else if (previewMode) {
            title = "\u00A7e\u00A7lBED WARS";
            lines.add("\u00A7cRed: \u00A7a\u2714");
            lines.add("\u00A79Blue: \u00A7a\u2714");
            lines.add("\u00A7aGreen: \u00A7c\u2716");
            lines.add("\u00A7ewww.hypixel.net");
        }

        if (title.isEmpty() && lines.isEmpty()) return new int[]{96, 40};

        title = applyFilters(title);
        int maxW = SlateGuiHelper.textWidth(tr, title);
        List<String> cleanLines = new ArrayList<String>(lines.size());
        for (int i = 0; i < lines.size(); i++) {
            String s = applyFilters(lines.get(i));
            cleanLines.add(s);
            maxW = Math.max(maxW, SlateGuiHelper.textWidth(tr, s));
        }

        int w = maxW + 14;
        int h = 16 + cleanLines.size() * 10 + 4;
        drawStyledPanel(w, h);

        SlateGuiHelper.drawCenteredText(tr, title, w * 0.5F, 4.0F, textColor.resolveArgb(0.0F), textShadow.get());
        int cy = 16;
        for (int i = 0; i < cleanLines.size(); i++) {
            SlateGuiHelper.drawText(tr, cleanLines.get(i), 6.0F, cy, textColor.resolveArgb(0.0F), textShadow.get());
            cy += 10;
        }
        return new int[]{w, h};
    }

    private String applyFilters(String input) {
        if (input == null) return "";
        String out = LocalNicker.get().sanitize(input);
        String find = findText.get();
        if (find != null && !find.isEmpty()) {
            String rep = replaceText.get();
            if (rep == null) rep = "";
            out = out.replace(find, rep);
        }
        return out;
    }

    private List<String> readScoreboardLines(Minecraft mc) {
        List<String> out = new ArrayList<String>();
        if (mc == null || mc.world == null) return out;
        try {
            Object sb = null;
            for (Method m : mc.world.getClass().getMethods()) {
                if (m.getParameterTypes().length == 0 && m.getName().toLowerCase().contains("scoreboard")) {
                    sb = m.invoke(mc.world);
                    break;
                }
            }
            if (sb == null) return out;

            Object sidebarObj = null;
            for (Method m : sb.getClass().getMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 1 && p[0] == int.class && m.getName().toLowerCase().contains("objective")) {
                    sidebarObj = m.invoke(sb, Integer.valueOf(1)); // Slot 1 = Sidebar
                    break;
                }
            }
            if (sidebarObj == null) return out;

            String title = "";
            for (Method m : sidebarObj.getClass().getMethods()) {
                if (m.getParameterTypes().length == 0 && m.getReturnType() == String.class
                        && m.getName().toLowerCase().contains("displayname")) {
                    Object r = m.invoke(sidebarObj);
                    if (r instanceof String) title = (String) r;
                    break;
                }
            }
            out.add(title.isEmpty() ? "Scoreboard" : title);

            Collection<?> scores = null;
            for (Method m : sb.getClass().getMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 1 && p[0].isInstance(sidebarObj) && Collection.class.isAssignableFrom(m.getReturnType())) {
                    scores = (Collection<?>) m.invoke(sb, sidebarObj);
                    break;
                }
            }
            if (scores == null) return out;

            List<Object[]> entries = new ArrayList<Object[]>();
            for (Object sc : scores) {
                if (sc == null) continue;
                String owner = "";
                int points = 0;
                for (Method sm : sc.getClass().getMethods()) {
                    if (sm.getParameterTypes().length != 0) continue;
                    String sn = sm.getName().toLowerCase();
                    if (sm.getReturnType() == String.class && (sn.contains("owner") || sn.contains("player"))) {
                        Object o = sm.invoke(sc);
                        if (o instanceof String) owner = (String) o;
                    } else if (sm.getReturnType() == int.class && (sn.contains("score") || sn.contains("point"))) {
                        Object o = sm.invoke(sc);
                        if (o instanceof Integer) points = ((Integer) o).intValue();
                    }
                }
                if (!owner.isEmpty() && !owner.startsWith("#")) {
                    String formatted = resolveTeamFormatted(sb, owner);
                    if (!hideRedNumbers.get()) formatted += " \u00A7c" + points;
                    entries.add(new Object[]{Integer.valueOf(points), formatted});
                }
            }

            Collections.sort(entries, new Comparator<Object[]>() {
                @Override
                public int compare(Object[] a, Object[] b) {
                    return Integer.compare(((Integer) b[0]).intValue(), ((Integer) a[0]).intValue());
                }
            });

            int limit = Math.min(15, entries.size());
            for (int i = 0; i < limit; i++) {
                out.add((String) entries.get(i)[1]);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private String resolveTeamFormatted(Object sb, String owner) {
        try {
            for (Method m : sb.getClass().getMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 1 && p[0] == String.class && m.getName().toLowerCase().contains("team")) {
                    Object team = m.invoke(sb, owner);
                    if (team != null) {
                        String pref = "", suff = "";
                        for (Method tm : team.getClass().getMethods()) {
                            if (tm.getParameterTypes().length == 0 && tm.getReturnType() == String.class) {
                                String tn = tm.getName().toLowerCase();
                                if (tn.contains("prefix")) pref = String.valueOf(tm.invoke(team));
                                else if (tn.contains("suffix")) suff = String.valueOf(tm.invoke(team));
                            }
                        }
                        return pref + owner + suff;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return owner;
    }
}
