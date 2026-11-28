package com.example.hitjump;

import net.minecraft.client.Minecraft;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

public class CoachCombatAdvisor {
    public static class CombatReport {
        public final List<String> alerts = new ArrayList<String>();
        public int maxPriority = -1;
        public boolean highVoidRisk = false;
        public boolean isolatedTarget = false;
        public String isolatedName = "";
        public String readinessSummary = "Ready";
    }

    private static boolean blockCheckSearched = false;
    private static Method worldIsAirMethod = null;
    private static Constructor<?> blockPosCtor = null;

    public static CombatReport evaluate(Minecraft client, CoachMatchState state, HitJumpConfig c) {
        CombatReport report = new CombatReport();
        if (state == null || client == null || client.player == null) {
            return report;
        }

        // 1. Void-Risk Terrain Monitor (checks 4 cardinal neighbors below feet)
        report.highVoidRisk = isHighVoidRisk(client, state);

        // 2. Isolation vs. Outnumbered Detector (visible enemies within 18m)
        int groupedNear = 0;
        CoachMatchState.EnemyProfile soloEnemy = null;
        if (!c.coachStrictSafeMode) {
            List<CoachMatchState.EnemyProfile> near = new ArrayList<CoachMatchState.EnemyProfile>();
            for (CoachMatchState.EnemyProfile ep : state.enemies.values()) {
                if (ep.visibleNow && ep.lastDist <= 18.0D) {
                    near.add(ep);
                }
            }
            groupedNear = near.size();
            if (groupedNear == 1) {
                soloEnemy = near.get(0);
                report.isolatedTarget = true;
                report.isolatedName = soloEnemy.team.isEmpty() ? soloEnemy.name : soloEnemy.team;
            }
        }

        // 3. Golden Apple Combat & Gear-Gap Advisor (HP / Prot / Sharpness / Feather Falling)
        if (state.gappleCount > 0 && state.selfAbsorption <= 0.1F) {
            String invTag = state.gappleInHotbar ? "" : " \u00A7e(in inv!)";
            if (state.selfHp > 0.1F && state.selfHp <= 12.0F && (state.inCombat || state.visibleEnemiesWithin16m > 0)) {
                addAlert(report, "\u00A7c\u00A7l! Low HP (" + String.format("%.1f", state.selfHp / 2.0F)
                        + "\u2764) -> Eat GApple!" + invTag, FocusArrowsRenderer.PRIO_URGENT);
            } else if (!c.coachStrictSafeMode && state.nearestEnemy != null
                    && state.nearestEnemy.visibleNow && state.nearestEnemy.lastDist <= 16.0D) {
                CoachMatchState.EnemyProfile en = state.nearestEnemy;
                StringBuilder gapReasons = new StringBuilder();
                if (en.lastHp >= state.selfHp + 3.0F) gapReasons.append("HP");
                if (en.totalProt > state.selfTotalProt || en.armorTier > state.selfArmorTier) {
                    appendReason(gapReasons, "Prot");
                }
                if (en.sharpLevel > state.selfSharpLevel || en.swordTier > state.selfSwordTier) {
                    appendReason(gapReasons, "Sharp");
                }
                if (en.hasFeatherFalling && !state.selfHasFeatherFalling) {
                    appendReason(gapReasons, "FF");
                }
                if (gapReasons.length() > 0) {
                    String who = en.team.isEmpty() ? "Enemy" : en.team;
                    addAlert(report, "\u00A7e\u00A7lPre-Gap! \u00A7f" + who + " beats you ("
                            + gapReasons.toString() + ")" + invTag, FocusArrowsRenderer.PRIO_HIGH);
                }
            }
        }

        // 4. Fight Readiness & Commitment Override (overrides Aggressive playstyle if suicidal)
        boolean lowHp = (state.selfHp > 0.1F && state.selfHp <= 12.0F);
        boolean heavyLoot = (state.diamonds >= 4 || state.emeralds >= 2);
        boolean noBlocks = (state.totalBlocks < 6);

        if (groupedNear >= 2 && (lowHp || state.survivalModifier)) {
            report.readinessSummary = "Risky (1v" + groupedNear + ")";
            addAlert(report, "\u00A7c\u00A7l! 1v" + groupedNear + " + "
                    + (lowHp ? "Low HP" : "No Bed") + " -> Disengage / Isolate!", FocusArrowsRenderer.PRIO_URGENT);
        } else if (report.highVoidRisk && (state.inCombat || groupedNear >= 1) && noBlocks) {
            report.readinessSummary = "High Void Risk";
            addAlert(report, "\u00A7c\u00A7l! HIGH VOID RISK (No blocks) -> Back off bridge!", FocusArrowsRenderer.PRIO_URGENT);
        } else if (report.highVoidRisk && (state.inCombat || groupedNear >= 1) && heavyLoot) {
            report.readinessSummary = "Loot Void Risk";
            addAlert(report, "\u00A76! Narrow bridge w/ loot (" + state.diamonds + "d " + state.emeralds + "e) -> Don't trade!",
                    FocusArrowsRenderer.PRIO_HIGH);
        } else if (lowHp && state.gappleCount == 0 && groupedNear >= 1) {
            report.readinessSummary = "Low HP (No Gap)";
            addAlert(report, "\u00A7c! Low HP & 0 Gapples -> Avoid open fight!", FocusArrowsRenderer.PRIO_HIGH);
        } else if (soloEnemy != null && state.selfHp >= 15.0F && !heavyLoot && c.coachPlaystyle >= 1) {
            report.readinessSummary = "1v1 Ready";
            if (c.coachCommentaryLevel >= 3 && soloEnemy.lastDist <= 14.0D) {
                addAlert(report, "\u00A7a" + report.isolatedName + " isolated ("
                        + Math.round(soloEnemy.lastDist) + "m) -> Clean 1v1!", FocusArrowsRenderer.PRIO_NORMAL);
            }
        }

        // 5. Visible Utility Warnings (Fireball / Bow / KB Stick)
        if (!c.coachStrictSafeMode && state.nearestEnemy != null && state.nearestEnemy.visibleNow) {
            CoachMatchState.EnemyProfile en = state.nearestEnemy;
            String who = en.team.isEmpty() ? "Enemy" : en.team;
            if (en.holdingFireball && en.lastDist <= 28.0D) {
                addAlert(report, "\u00A76! " + who + " holding FIREBALL (" + Math.round(en.lastDist) + "m)",
                        FocusArrowsRenderer.PRIO_HIGH);
            } else if (en.holdingKbStick && report.highVoidRisk && en.lastDist <= 14.0D) {
                addAlert(report, "\u00A7c! " + who + " has KB STICK on bridge -> Watch void!",
                        FocusArrowsRenderer.PRIO_URGENT);
            } else if (en.holdingBow && en.lastDist <= 34.0D) {
                addAlert(report, "\u00A76! " + who + " holding BOW -> Don't bridge flat!",
                        FocusArrowsRenderer.PRIO_NORMAL);
            }
        }

        return report;
    }

    private static boolean isHighVoidRisk(Minecraft client, CoachMatchState state) {
        ensureBlockCheck(client.world);
        if (worldIsAirMethod == null || blockPosCtor == null) {
            return false;
        }
        int bx = (int) Math.floor(state.selfX);
        int by = (int) Math.floor(state.selfY) - 1;
        int bz = (int) Math.floor(state.selfZ);
        if (by < 5) return true;

        int airSides = 0;
        int[][] offsets = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int i = 0; i < offsets.length; i++) {
            int nx = bx + offsets[i][0];
            int nz = bz + offsets[i][1];
            if (isAirAt(client.world, nx, by, nz) && isAirAt(client.world, nx, by - 1, nz) && isAirAt(client.world, nx, by - 2, nz)) {
                airSides++;
            }
        }
        return airSides >= 2;
    }

    private static boolean isAirAt(Object world, int x, int y, int z) {
        try {
            Object pos = blockPosCtor.newInstance(x, y, z);
            Object res = worldIsAirMethod.invoke(world, pos);
            return Boolean.TRUE.equals(res);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void ensureBlockCheck(Object world) {
        if (blockCheckSearched || world == null) return;
        blockCheckSearched = true;
        try {
            for (Method m : world.getClass().getMethods()) {
                if (m.getReturnType() != boolean.class) continue;
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 1 && !p[0].isPrimitive() && !p[0].getName().startsWith("java.")) {
                    try {
                        Constructor<?> ctor = p[0].getConstructor(int.class, int.class, int.class);
                        String mn = m.getName().toLowerCase();
                        if (mn.contains("air") || mn.equals("d")) {
                            worldIsAirMethod = m;
                            blockPosCtor = ctor;
                            return;
                        }
                    } catch (Throwable ignored) {}
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void appendReason(StringBuilder sb, String part) {
        if (sb.length() > 0) sb.append("+");
        sb.append(part);
    }

    private static void addAlert(CombatReport r, String msg, int prio) {
        if (r.alerts.size() < 2) {
            r.alerts.add(msg);
        }
        if (prio > r.maxPriority) {
            r.maxPriority = prio;
        }
    }
}
