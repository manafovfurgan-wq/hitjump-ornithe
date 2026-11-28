package com.example.hitjump;

import net.minecraft.client.Minecraft;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class CoachEngine {
    private static final CoachMatchState STATE = new CoachMatchState();

    // Chat dedup state (reads BedwarsAdvisor.getRecentFormattedChat() cleanly without touching mixins)
    private static String lastSeenTopChat = null;
    private static int lastSeenChatCount = 0;

    // Local Acoustic Radar sound reflection cache
    private static boolean soundMgrSearched = false;
    private static Object soundManagerObj = null;
    private static Field playingSoundsMapField = null;
    private static Method soundGetLocMethod = null;
    private static final Set<Object> seenSoundInstances = new HashSet<Object>();
    private static int engineTick = 0;

    // Anti-flicker hysteresis state for primary macro decision
    private static String lockedActionId = "";
    private static double lockedActionScore = 0.0D;
    private static long lockedActionMs = 0L;
    private static String lastMacroLine = "";
    private static String lastOrLine = "";

    private static class ActionCandidate {
        final String id;
        final String shortLabel;
        final String directive;
        final String why;
        final String confidence;
        final double score;
        final int priority;
        final int widgetId;

        ActionCandidate(String id, String shortLabel, String directive, String why,
                        String confidence, double score, int priority, int widgetId) {
            this.id = id;
            this.shortLabel = shortLabel;
            this.directive = directive;
            this.why = why;
            this.confidence = confidence;
            this.score = score;
            this.priority = priority;
            this.widgetId = widgetId;
        }
    }

    public static CoachMatchState getState() {
        return STATE;
    }

    public static void markSelfAction() {
        STATE.lastSelfActionSoundMs = System.currentTimeMillis();
    }

    public static void tick(Minecraft client) {
        if (client == null || client.player == null || client.world == null) {
            return;
        }
        HitJumpConfig c = HitJumpConfig.getInstance();
        if (!c.bedwarsTipsEnabled) {
            return;
        }

        engineTick++;
        long now = System.currentTimeMillis();

        // 1. Poll incoming chat from BedwarsAdvisor & acoustic events from local SoundManager
        pollNewChatLines();
        if (engineTick % 2 == 0) {
            pollAcousticRadar(client);
        }

        // 2. Run 5-stream client sensors
        CoachSensors.tick(client, STATE);

        // 3. Advance generator baseline timers if no hologram resynced them yet
        advanceGeneratorClocks(now);

        // 4. Prune expired & auto-invalidated opportunities
        pruneOpportunities(now);

        // 5. Update match phase, momentum, and 0-100 enemy threat scores
        updatePhaseAndMomentum(now);
        updateThreatScores(now);

        // 6. Build live HUD outputs & Focus Arrows every 4 ticks (5x/sec, zero stutter)
        if (engineTick % 4 == 0) {
            evaluateAndBuildHud(c, now);
        }
    }

    // ---------- Chat & Acoustic Bridges ----------

    private static void pollNewChatLines() {
        List<String> recent = BedwarsAdvisor.getRecentFormattedChat();
        if (recent == null || recent.isEmpty()) {
            lastSeenTopChat = null;
            lastSeenChatCount = 0;
            return;
        }
        String top = recent.get(0);
        if (top != null && top.equals(lastSeenTopChat) && recent.size() == lastSeenChatCount) {
            return;
        }
        List<String> fresh = new ArrayList<String>();
        for (int i = 0; i < recent.size() && i < 12; i++) {
            String line = recent.get(i);
            if (line == null) continue;
            if (lastSeenTopChat != null && line.equals(lastSeenTopChat)) {
                break;
            }
            fresh.add(line);
        }
        lastSeenTopChat = top;
        lastSeenChatCount = recent.size();

        // Process oldest fresh line first
        for (int i = fresh.size() - 1; i >= 0; i--) {
            CoachSensors.onChatMessage(fresh.get(i), STATE);
        }
    }

    private static void pollAcousticRadar(Minecraft client) {
        ensureSoundManager(client);
        if (soundManagerObj == null || playingSoundsMapField == null) return;
        try {
            Object mapObj = playingSoundsMapField.get(soundManagerObj);
            if (!(mapObj instanceof Map)) return;
            Map playing = (Map) mapObj;
            if (playing.isEmpty()) {
                if (seenSoundInstances.size() > 64) seenSoundInstances.clear();
                return;
            }
            for (Object soundObj : playing.values()) {
                if (soundObj == null || seenSoundInstances.contains(soundObj)) continue;
                seenSoundInstances.add(soundObj);
                String loc = extractSoundLocation(soundObj);
                if (loc != null && !loc.isEmpty()) {
                    CoachSensors.onLocalSound(loc, STATE);
                }
            }
            if (seenSoundInstances.size() > 256) {
                seenSoundInstances.clear();
            }
        } catch (Throwable ignored) {
        }
    }

    private static void ensureSoundManager(Minecraft client) {
        if (soundMgrSearched || client == null) return;
        soundMgrSearched = true;
        try {
            for (Field f : client.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive() || isSkippable(f.getType())) continue;
                f.setAccessible(true);
                Object handler = f.get(client);
                if (handler == null || handler.getClass().isArray()) continue;
                for (Field hf : handler.getClass().getDeclaredFields()) {
                    if (Modifier.isStatic(hf.getModifiers()) || hf.getType().isPrimitive() || isSkippable(hf.getType())) continue;
                    hf.setAccessible(true);
                    Object mgr = hf.get(handler);
                    if (mgr == null || mgr.getClass().isArray()) continue;
                    for (Field mf : mgr.getClass().getDeclaredFields()) {
                        if (!Modifier.isStatic(mf.getModifiers()) && Map.class.isAssignableFrom(mf.getType())) {
                            mf.setAccessible(true);
                            Object mVal = mf.get(mgr);
                            if (mVal instanceof Map) {
                                String fName = mf.getType().getName();
                                if (fName.contains("BiMap") || fName.contains("HashBiMap")) {
                                    soundManagerObj = mgr;
                                    playingSoundsMapField = mf;
                                    return;
                                }
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static String extractSoundLocation(Object soundObj) {
        if (soundObj == null) return null;
        try {
            if (soundGetLocMethod == null) {
                for (Method m : soundObj.getClass().getMethods()) {
                    if (m.getParameterTypes().length == 0 && !m.getReturnType().isPrimitive()
                            && !isSkippable(m.getReturnType()) && m.getReturnType() != String.class) {
                        Object res = m.invoke(soundObj);
                        if (res != null) {
                            String s = res.toString();
                            if (s.contains(":") || s.contains(".")) {
                                soundGetLocMethod = m;
                                return s;
                            }
                        }
                    }
                }
            } else {
                Object res = soundGetLocMethod.invoke(soundObj);
                return (res != null) ? res.toString() : null;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    // ---------- Phase, Momentum & Threat Scoring ----------

    private static void advanceGeneratorClocks(long now) {
        if (STATE.nextDiamondDropMs <= now) {
            STATE.nextDiamondDropMs = now + STATE.getDiamondIntervalSec() * 1000L;
        }
        if (STATE.nextEmeraldDropMs <= now) {
            STATE.nextEmeraldDropMs = now + STATE.getEmeraldIntervalSec() * 1000L;
        }
    }

    private static void pruneOpportunities(long now) {
        for (int i = STATE.opportunities.size() - 1; i >= 0; i--) {
            CoachMatchState.OpportunityWindow w = STATE.opportunities.get(i);
            boolean expired = (now >= w.expiresMs);
            boolean invalidated = false;

            if ("TRAP_TRIGGERED".equals(w.type)) {
                if (!STATE.ownBedAlive || (STATE.hasHomePos && STATE.distToHome < 13.0D)) {
                    invalidated = true;
                }
            } else if ("DEFENDER_DOWN".equals(w.type) || "KILL_DC".equals(w.type)) {
                CoachMatchState.TeamInfo ti = STATE.getTeam(w.team);
                if (ti != null && (!ti.bedAlive || ti.eliminated)) {
                    invalidated = true;
                }
            }
            if (expired || invalidated) {
                STATE.opportunities.remove(i);
            }
        }
    }

    private static void updatePhaseAndMomentum(long now) {
        // 30s rolling momentum counters
        for (int i = STATE.recentBedBreakTimes.size() - 1; i >= 0; i--) {
            if (now - STATE.recentBedBreakTimes.get(i).longValue() > 30000L) STATE.recentBedBreakTimes.remove(i);
        }
        for (int i = STATE.recentFinalKillTimes.size() - 1; i >= 0; i--) {
            if (now - STATE.recentFinalKillTimes.get(i).longValue() > 30000L) STATE.recentFinalKillTimes.remove(i);
        }
        STATE.recentBedsBroken30s = STATE.recentBedBreakTimes.size();
        STATE.recentFinals30s = STATE.recentFinalKillTimes.size();

        if (STATE.recentBedsBroken30s >= 2 || STATE.recentFinals30s >= 3) {
            STATE.momentumState = "Chaotic";
        } else if (STATE.recentBedsBroken30s >= 1 || STATE.recentFinals30s >= 2) {
            STATE.momentumState = "Escalating";
        } else {
            STATE.momentumState = "Quiet";
        }

        // Board-state driven Phase Classifier (not clock-only)
        long elapsedSec = Math.max(0L, (now - STATE.matchStartMs) / 1000L);
        int queue = STATE.getEffectiveQueue(HitJumpConfig.getInstance());
        String evLow = STATE.nextEventName.toLowerCase();

        boolean lateEvent = evLow.contains("bed gone") || evLow.contains("bed destruction") || evLow.contains("sudden death");
        boolean fewTeams = (queue == CoachMatchState.QUEUE_4V4)
                ? (STATE.enemyBedsAliveCount == 0 || !STATE.ownBedAlive)
                : (STATE.aliveTeamsCount > 0 && STATE.aliveTeamsCount <= 3);

        if (STATE.enemyBedsAliveCount == 0 && STATE.inBedwarsMatch) {
            STATE.matchPhase = CoachMatchState.PHASE_ENDGAME;
        } else if (lateEvent || STATE.emeraldTier >= 3 || (fewTeams && elapsedSec > 120L)) {
            STATE.matchPhase = CoachMatchState.PHASE_ENDGAME;
        } else if (elapsedSec >= 90L || STATE.diamondTier >= 2 || STATE.recentBedsBroken30s > 0 || !STATE.ownBedAlive) {
            STATE.matchPhase = CoachMatchState.PHASE_MIDGAME;
        } else {
            STATE.matchPhase = CoachMatchState.PHASE_OPENING;
        }
        STATE.survivalModifier = !STATE.ownBedAlive;
    }

    private static void updateThreatScores(long now) {
        int bestScore = -1;
        String bestTeam = "";
        for (CoachMatchState.TeamInfo ti : STATE.teams.values()) {
            if (!ti.present || ti.isOwnTeam || ti.eliminated) {
                ti.threatScore = 0;
                continue;
            }
            int score = 0;
            if (ti.bedAlive) score += 20;
            score += Math.min(30, Math.max(1, ti.aliveCount) * 10);
            score += Math.min(30, ti.bedsBroken * 16 + ti.finalKills * 9 + ti.recentKills * 3);
            if (ti.spottedDiaGear) score += 15;
            score += Math.min(24, ti.basePressures * 12);
            if (ti.lastSeenMs > 0L && (now - ti.lastSeenMs) < 22000L) score += 8;
            if (score > 100) score = 100;
            ti.threatScore = score;

            if (score > bestScore) {
                bestScore = score;
                bestTeam = ti.name;
            }
        }
        STATE.topThreatTeam = bestTeam;
    }

    // ---------- Unified Decision Scorer & HUD Builder ----------

    private static void evaluateAndBuildHud(HitJumpConfig c, long now) {
        STATE.hudMicroLines.clear();
        STATE.hudMacroLines.clear();
        STATE.hudExplainLines.clear();
        STATE.hudNeglectLine = "";

        // Silent Shadow mode suppresses in-match HUD completely
        if (c.coachMasteryMode == 2 && !c.bedwarsTipsDemo) {
            STATE.hudTimerStrip = "";
            FocusArrowsRenderer.clearAll();
            return;
        }

        if (!STATE.inBedwarsMatch) {
            STATE.hudTimerStrip = "";
            return;
        }

        // 1. Timer Strip (hidden in Challenger mode to prevent timer dependency)
        if (c.coachMasteryMode == 0) {
            int diaSec = Math.max(0, (int) Math.ceil((STATE.nextDiamondDropMs - now) / 1000.0D));
            int emSec = Math.max(0, (int) Math.ceil((STATE.nextEmeraldDropMs - now) / 1000.0D));
            String diaTierStr = tierRoman(STATE.diamondTier);
            String emTierStr = tierRoman(STATE.emeraldTier);
            String trapColor = (STATE.activeTrapCount == 0 && STATE.ownBedAlive) ? "\u00A7c" : "\u00A7e";
            STATE.hudTimerStrip = "\u00A7bDia " + diaTierStr + ": " + diaSec + "s \u00A77| \u00A7aEm " + emTierStr
                    + ": " + emSec + "s \u00A77| " + trapColor + "Traps: " + STATE.activeTrapCount
                    + " \u00A77| \u00A7f" + STATE.phaseTag();
        } else {
            STATE.hudTimerStrip = "\u00A77[" + STATE.phaseTag() + " | " + STATE.momentumState + "]";
        }

        // 2. Micro / Combat Alerts (always active, highest priority first)
        int topMicroPrio = buildMicroAlerts(c, now);

        // 3. Quick Neglect Guard alerts (full 9-slot system arrives in Wave 4)
        int neglectPrio = buildNeglectPreview(c);

        // 4. Unified Strategic Decision Engine -> Macro / OR / Explain boxes
        boolean suppressMacro = c.coachCombatQuiet && STATE.inCombat;
        List<ActionCandidate> candidates = scoreStrategicActions(c, now);
        if (!candidates.isEmpty()) {
            Collections.sort(candidates, new Comparator<ActionCandidate>() {
                @Override
                public int compare(ActionCandidate a, ActionCandidate b) {
                    return Double.compare(b.score, a.score);
                }
            });

            ActionCandidate primary = applyHysteresis(candidates, now);
            ActionCandidate alt = (c.coachOrLevel >= 1 && candidates.size() >= 2) ? candidates.get(1) : null;
            ActionCandidate alt2 = (c.coachOrLevel >= 2 && candidates.size() >= 3) ? candidates.get(2) : null;

            if (!suppressMacro) {
                formatMacroOutput(c, primary, alt);
            }
            buildExplainCard(primary, alt, alt2);

            if (!suppressMacro && primary.priority >= FocusArrowsRenderer.PRIO_NORMAL) {
                FocusArrowsRenderer.pushTarget("macro", HudSuiteRenderer.W_COACH_MACRO,
                        primary.priority, 1, primary.shortLabel, 4500L);
            } else {
                FocusArrowsRenderer.resolveTarget("macro");
            }
        } else {
            FocusArrowsRenderer.resolveTarget("macro");
        }

        // Sync Focus Arrows for Micro & Neglect
        if (!STATE.hudMicroLines.isEmpty() && topMicroPrio >= FocusArrowsRenderer.PRIO_HIGH) {
            FocusArrowsRenderer.pushTarget("micro", HudSuiteRenderer.W_COACH_MICRO,
                    topMicroPrio, STATE.hudMicroLines.size(), "COMBAT", 4000L);
        } else {
            FocusArrowsRenderer.resolveTarget("micro");
        }

        if (!STATE.hudNeglectLine.isEmpty() && neglectPrio >= FocusArrowsRenderer.PRIO_NORMAL) {
            FocusArrowsRenderer.pushTarget("neglect", HudSuiteRenderer.W_COACH_NEGLECT,
                    neglectPrio, 1, "NEGLECT", 5000L);
        } else {
            FocusArrowsRenderer.resolveTarget("neglect");
        }
    }

    private static int buildMicroAlerts(HitJumpConfig c, long now) {
        int maxPrio = -1;

        // A. Urgent/High Opportunity Windows (Trap, Kill DC, Reconnect Ambush, Acoustic Pearl/TNT/Pot/FB, Respawn)
        List<CoachMatchState.OpportunityWindow> microOps = new ArrayList<CoachMatchState.OpportunityWindow>();
        for (int i = 0; i < STATE.opportunities.size(); i++) {
            CoachMatchState.OpportunityWindow w = STATE.opportunities.get(i);
            if (w.targetWidget == HudSuiteRenderer.W_COACH_MICRO) {
                microOps.add(w);
            }
        }
        Collections.sort(microOps, new Comparator<CoachMatchState.OpportunityWindow>() {
            @Override
            public int compare(CoachMatchState.OpportunityWindow a, CoachMatchState.OpportunityWindow b) {
                return Integer.compare(b.priority, a.priority);
            }
        });

        for (int i = 0; i < microOps.size() && STATE.hudMicroLines.size() < 2; i++) {
            CoachMatchState.OpportunityWindow w = microOps.get(i);
            if (w.priority > maxPrio) maxPrio = w.priority;

            String prefix = (w.priority >= FocusArrowsRenderer.PRIO_URGENT) ? "\u00A7c\u00A7l! " : "\u00A7e\u00A7l* ";
            if ("DEFENDER_DOWN".equals(w.type)) {
                double rem = Math.max(0.0D, (w.expiresMs - now) / 1000.0D);
                String tag = (rem <= 1.6D)
                        ? (w.team + " respawns " + String.format("%.1fs", rem) + " -> Watch spawn-prot!")
                        : (w.team + " down (" + String.format("%.1fs", rem) + "s bed window)");
                STATE.hudMicroLines.add(prefix + "\u00A7f" + tag);
            } else if ("TRAP_TRIGGERED".equals(w.type)) {
                boolean cheapLoot = (STATE.diamonds == 0 && STATE.emeralds == 0 && STATE.gold < 6);
                if (STATE.visibleTeammatesNearHome > 0) {
                    STATE.hudMicroLines.add("\u00A7e\u00A7l! TRAP! \u00A7fTeammate at base — push OR return");
                } else if (STATE.distToHome > 38.0D && cheapLoot) {
                    STATE.hudMicroLines.add("\u00A7c\u00A7l! TRAP + LOW LOOT -> VOID NOW (5s)!");
                } else {
                    STATE.hudMicroLines.add("\u00A7c\u00A7l! TRAP TRIGGERED! \u00A7f" + (cheapLoot ? "Return now!" : "E-Chest / Defend!"));
                }
            } else {
                String line = (c.coachCommentaryLevel <= 1) ? w.headline : (w.headline + " \u00A77- " + w.detail);
                STATE.hudMicroLines.add(prefix + "\u00A7f" + line);
            }
        }

        // B. Golden Apple Combat & Gear-Gap Advisor (HP / Prot / Sharpness / Feather Falling)
        if (STATE.hudMicroLines.size() < 2 && STATE.gappleCount > 0 && STATE.selfAbsorption <= 0.1F) {
            String invTag = STATE.gappleInHotbar ? "" : " \u00A7e(in inv!)";
            if (STATE.selfHp > 0.1F && STATE.selfHp <= 12.0F && (STATE.inCombat || STATE.visibleEnemiesWithin16m > 0)) {
                STATE.hudMicroLines.add("\u00A7c\u00A7l! Low HP (" + String.format("%.1f", STATE.selfHp / 2.0F) + "\u2764) -> Eat GApple!" + invTag);
                maxPrio = Math.max(maxPrio, FocusArrowsRenderer.PRIO_URGENT);
            } else if (!c.coachStrictSafeMode && STATE.nearestEnemy != null && STATE.nearestEnemy.visibleNow && STATE.nearestEnemy.lastDist <= 16.0D) {
                CoachMatchState.EnemyProfile en = STATE.nearestEnemy;
                StringBuilder reasons = new StringBuilder();
                if (en.lastHp >= STATE.selfHp + 3.0F) reasons.append("HP");
                if (en.totalProt > STATE.selfTotalProt || en.armorTier > STATE.selfArmorTier) {
                    if (reasons.length() > 0) reasons.append("+");
                    reasons.append("Prot");
                }
                if (en.sharpLevel > STATE.selfSharpLevel || en.swordTier > STATE.selfSwordTier) {
                    if (reasons.length() > 0) reasons.append("+");
                    reasons.append("Sharp");
                }
                if (en.hasFeatherFalling && !STATE.selfHasFeatherFalling) {
                    if (reasons.length() > 0) reasons.append("+");
                    reasons.append("FF");
                }
                if (reasons.length() > 0) {
                    String who = en.team.isEmpty() ? "Enemy" : en.team;
                    STATE.hudMicroLines.add("\u00A7e\u00A7lPre-Gap! \u00A7f" + who + " beats you (" + reasons.toString() + ")" + invTag);
                    maxPrio = Math.max(maxPrio, FocusArrowsRenderer.PRIO_HIGH);
                }
            }
        }

        // C. Visible Threat Utility / Outnumbered / Teammate Dead warnings
        if (STATE.hudMicroLines.size() < 2 && !c.coachStrictSafeMode && STATE.nearestEnemy != null && STATE.nearestEnemy.visibleNow) {
            CoachMatchState.EnemyProfile en = STATE.nearestEnemy;
            if (STATE.visibleEnemiesWithin16m >= 2 && STATE.selfHp <= 15.0F) {
                STATE.hudMicroLines.add("\u00A7c\u00A7l! 1v" + STATE.visibleEnemiesWithin16m + " + Low HP -> Disengage!");
                maxPrio = Math.max(maxPrio, FocusArrowsRenderer.PRIO_URGENT);
            } else if (en.holdingFireball && en.lastDist <= 28.0D) {
                STATE.hudMicroLines.add("\u00A76! " + (en.team.isEmpty() ? "Enemy" : en.team) + " holding FIREBALL (" + Math.round(en.lastDist) + "m)");
                maxPrio = Math.max(maxPrio, FocusArrowsRenderer.PRIO_HIGH);
            } else if (en.holdingBow && en.lastDist <= 34.0D) {
                STATE.hudMicroLines.add("\u00A76! " + (en.team.isEmpty() ? "Enemy" : en.team) + " holding BOW -> Don't bridge flat!");
                maxPrio = Math.max(maxPrio, FocusArrowsRenderer.PRIO_NORMAL);
            }
        }

        if (STATE.hudMicroLines.size() < 2 && STATE.teammateRespawnUntilMs > now && STATE.visibleEnemiesWithin16m >= 2) {
            double rem = (STATE.teammateRespawnUntilMs - now) / 1000.0D;
            STATE.hudMicroLines.add("\u00A7eTeammate dead (" + String.format("%.1fs", rem) + "s) -> Stall, don't 1v2!");
            maxPrio = Math.max(maxPrio, FocusArrowsRenderer.PRIO_HIGH);
        }

        return maxPrio;
    }

    private static int buildNeglectPreview(HitJumpConfig c) {
        if (STATE.totalBlocks < 12 && STATE.hasHomePos && STATE.distToHome > 18.0D) {
            STATE.hudNeglectLine = "\u00A7c\u00A7l[NEGLECT] \u00A7fLow blocks (" + STATE.totalBlocks + ") -> Restock before pushing!";
            return FocusArrowsRenderer.PRIO_URGENT;
        }
        if (STATE.enemyBedsAliveCount == 0 && STATE.pickOrAxeInHotbar) {
            STATE.hudNeglectLine = "\u00A76\u00A7l[NEGLECT] \u00A7f0 beds left -> Stash Pick/Axe to free hotbar";
            return FocusArrowsRenderer.PRIO_NORMAL;
        }
        if (STATE.hotbarFull && STATE.pickOrAxeInHotbar && STATE.survivalModifier) {
            STATE.hudNeglectLine = "\u00A76\u00A7l[NEGLECT] \u00A7fHotbar full -> Tuck Pick/Axe in E-Chest for utility";
            return FocusArrowsRenderer.PRIO_NORMAL;
        }
        if (STATE.gappleCount > 0 && !STATE.gappleInHotbar && STATE.survivalModifier) {
            STATE.hudNeglectLine = "\u00A76\u00A7l[NEGLECT] \u00A7fGApple trapped in main inv — move to hotbar!";
            return FocusArrowsRenderer.PRIO_HIGH;
        }
        return -1;
    }

    // ---------- Unified Strategic Action Scorer ----------

    private static List<ActionCandidate> scoreStrategicActions(HitJumpConfig c, long now) {
        List<ActionCandidate> list = new ArrayList<ActionCandidate>();
        double wO = 0.25D, wS = 0.20D, wR = 0.20D, wI = 0.20D, wC = 0.15D;
        if (c.coachPlaystyle == 0) { // Passive
            wS = 0.30D; wR = 0.24D; wO = 0.18D; wI = 0.16D; wC = 0.22D;
        } else if (c.coachPlaystyle == 2) { // Aggressive
            wO = 0.33D; wI = 0.26D; wS = 0.14D; wR = 0.16D; wC = 0.11D;
        }

        int queue = STATE.getEffectiveQueue(c);
        long elapsedSec = Math.max(0L, (now - STATE.matchStartMs) / 1000L);

        // 1. Opening First-Rush Planner
        if (STATE.matchPhase == CoachMatchState.PHASE_OPENING && elapsedSec < 75L) {
            int need = Math.max(0, STATE.recommendedStartBlocks - STATE.totalBlocks);
            String dir = (need > 0)
                    ? ("1st Rush: Buy " + STATE.recommendedStartBlocks + " wool (" + STATE.rushArchetype + ")")
                    : ("1st Rush READY (" + STATE.totalBlocks + " blocks) -> Push neighbor!");
            double sc = scoreFormula(wO, wS, wR, wI, wC, 80, 75, 70, 90, 20);
            list.add(new ActionCandidate("first_rush", "1ST RUSH", dir,
                    "Opening tempo sets map control", "CONFIRMED", sc, FocusArrowsRenderer.PRIO_NORMAL, HudSuiteRenderer.W_COACH_MACRO));
        }

        // 2. Rush Target Team (exploiting DC / Defender Down / High Threat)
        CoachMatchState.TeamInfo bestRush = selectBestRushTarget(now, queue);
        if (bestRush != null && STATE.totalBlocks >= 12) {
            boolean hasDcOrDown = hasActiveTeamWindow(bestRush.name, "KILL_DC", "DEFENDER_DOWN", "TEAM_DC");
            double opp = hasDcOrDown ? 95.0D : (55.0D + bestRush.threatScore * 0.35D);
            double saf = (STATE.selfHp >= 15.0F ? 70.0D : 35.0D) - (STATE.diamonds >= 4 ? 25.0D : 0.0D);
            double imp = bestRush.bedAlive ? (65.0D + bestRush.threatScore * 0.3D) : 60.0D;
            double cost = (STATE.survivalModifier ? 45.0D : 25.0D) + (STATE.visibleEnemiesWithin16m >= 2 ? 35.0D : 0.0D);
            double sc = scoreFormula(wO, wS, wR, wI, wC, opp, saf, 50, imp, cost);

            String reason = hasDcOrDown ? (bestRush.name + " down a defender")
                    : ("Threat #" + bestRush.threatScore + (bestRush.bedAlive ? " · Bed alive" : " · Finals"));
            String directive = (hasDcOrDown ? "RUSH " : "Target ") + bestRush.formattedName()
                    + (bestRush.bedAlive ? " Bed" : " Finals");
            list.add(new ActionCandidate("rush_" + bestRush.name, "RUSH " + bestRush.name.toUpperCase(),
                    directive, reason, hasDcOrDown ? "CONFIRMED" : "INFERRED",
                    sc, hasDcOrDown ? FocusArrowsRenderer.PRIO_HIGH : FocusArrowsRenderer.PRIO_NORMAL, HudSuiteRenderer.W_COACH_MACRO));
        }

        // 3. 3-Team Win-Condition ("Don't kill weak distraction")
        if (queue != CoachMatchState.QUEUE_4V4 && STATE.aliveTeamsCount == 3 && STATE.inBedwarsMatch) {
            CoachMatchState.TeamInfo sweeper = null, weak = null;
            for (CoachMatchState.TeamInfo ti : STATE.teams.values()) {
                if (!ti.present || ti.isOwnTeam || ti.eliminated) continue;
                if (ti.bedAlive && ti.threatScore >= 55) sweeper = ti;
                else if (!ti.bedAlive && ti.aliveCount <= 1) weak = ti;
            }
            if (sweeper != null && weak != null) {
                double sc = scoreFormula(wO, wS, wR, wI, wC, 82, 75, 50, 96, 20);
                list.add(new ActionCandidate("win_3team", "WIN COND",
                        "Don't kill weak " + weak.formattedName() + " -> Focus " + sweeper.formattedName() + " Bed",
                        "Let " + weak.name + " distract " + sweeper.name, "CONFIRMED",
                        sc, FocusArrowsRenderer.PRIO_HIGH, HudSuiteRenderer.W_COACH_MACRO));
            }
        }

        // 4. Diamond Generator Routing & Saturation Cap
        int diaSec = Math.max(0, (int) Math.ceil((STATE.nextDiamondDropMs - now) / 1000.0D));
        CoachMatchState.GeneratorNode bestDia = findBestDiamondGen(now);
        boolean diaCapped = (bestDia != null && (now - bestDia.lastVisitedMs) > (STATE.getDiamondIntervalSec() * 2500L));
        boolean needUpgrade = (!STATE.teamHasSharpness || STATE.teamProtLevel < 2 || (STATE.activeTrapCount == 0 && STATE.ownBedAlive));
        if (needUpgrade && STATE.visibleTeammatesAtDia == 0 && (diaSec <= 10 || diaCapped)) {
            String dirTag = (bestDia != null && !bestDia.dirLabel.isEmpty()) ? (bestDia.dirLabel + " Dia") : "Nearest Dia";
            String label = diaCapped ? ("Sweep " + dirTag + " (likely CAPPED)") : ("Grab " + dirTag + " (" + diaSec + "s)");
            double sc = scoreFormula(wO, wS, wR, wI, wC, diaCapped ? 88 : 74, 72, 92, 78, 22);
            list.add(new ActionCandidate("gen_dia", "DIA GEN", label,
                    STATE.activeTrapCount == 0 ? "Need Trap + Upgrades" : "Upgrade progression",
                    bestDia != null ? "OBSERVED" : "INFERRED", sc, FocusArrowsRenderer.PRIO_NORMAL, HudSuiteRenderer.W_COACH_MACRO));
        }

        // 5. Mid Emerald Control
        int emSec = Math.max(0, (int) Math.ceil((STATE.nextEmeraldDropMs - now) / 1000.0D));
        boolean crossFight = hasAnyWindowType("CROSS_MAP_FIGHT");
        if ((crossFight || emSec <= 14 || STATE.emeraldTier >= 2) && STATE.visibleTeammatesAtMid == 0) {
            String label = crossFight ? "Take Mid Ems (Enemies trading)" : ("Rotate Mid (" + emSec + "s Em)");
            double sc = scoreFormula(wO, wS, wR, wI, wC, crossFight ? 88 : 68, crossFight ? 74 : 48, 90, 74, STATE.diamonds >= 4 ? 55 : 30);
            list.add(new ActionCandidate("mid_ems", "MID EMS", label,
                    crossFight ? "Cross-map fight frees Mid" : "Emerald control",
                    crossFight ? "INFERRED" : "OBSERVED", sc, FocusArrowsRenderer.PRIO_NORMAL, HudSuiteRenderer.W_COACH_MACRO));
        }

        // 6. Bank & Spend (4-Currency + E-Chest Net Worth)
        int totDia = STATE.totalDiamonds();
        int totEm = STATE.totalEmeralds();
        int sharpCost = (queue == CoachMatchState.QUEUE_1S_2S) ? 4 : 8;
        int trapCost = (STATE.activeTrapCount == 0) ? 1 : (STATE.activeTrapCount == 1 ? 2 : 4);
        boolean heavyLoot = (STATE.diamonds >= 4 || STATE.emeralds >= 2 || STATE.gold >= 14);
        if (heavyLoot || (totDia >= sharpCost && !STATE.teamHasSharpness) || (totDia >= trapCost && STATE.activeTrapCount == 0 && STATE.ownBedAlive)) {
            String buy = recommendBestSpend(queue);
            double sc = scoreFormula(wO, wS, wR, wI, wC, 62, 90, 96, heavyLoot ? 84 : 72, 14);
            list.add(new ActionCandidate("bank_spend", "SHOP / BANK", buy,
                    heavyLoot ? "Protect carried loot — don't throw" : "Net worth ready (Bag + E-Chest)",
                    "CONFIRMED", sc, heavyLoot ? FocusArrowsRenderer.PRIO_HIGH : FocusArrowsRenderer.PRIO_NORMAL, HudSuiteRenderer.W_COACH_MACRO));
        }

        // 7. Safe Fallback Base (Eliminated Team Island)
        CoachMatchState.TeamInfo freeBase = findBestFreeBase();
        if (freeBase != null && (STATE.survivalModifier || STATE.selfHp <= 13.0F || STATE.visibleEnemiesWithin16m >= 2)) {
            double sc = scoreFormula(wO, wS, wR, wI, wC, 55, 95, 68, STATE.survivalModifier ? 85 : 62, 15);
            list.add(new ActionCandidate("fallback_" + freeBase.name, "FALLBACK",
                    "Fallback: " + freeBase.formattedName() + " Base (Free)",
                    "Eliminated island — heal/gen (other teams can still visit)", "CONFIRMED",
                    sc, FocusArrowsRenderer.PRIO_NORMAL, HudSuiteRenderer.W_COACH_MACRO));
        }

        return list;
    }

    private static String recommendBestSpend(int queue) {
        int totDia = STATE.totalDiamonds();
        int totEm = STATE.totalEmeralds();
        int sharpCost = (queue == CoachMatchState.QUEUE_1S_2S) ? 4 : 8;
        int protCost = nextProtCost(queue, STATE.teamProtLevel);
        int trapCost = (STATE.activeTrapCount == 0) ? 1 : (STATE.activeTrapCount == 1 ? 2 : 4);

        if (totEm >= 4 && STATE.pearlCount == 0 && (STATE.survivalModifier || STATE.matchPhase == CoachMatchState.PHASE_ENDGAME)) {
            return "Spend 4 Em -> Buy Ender Pearl" + (STATE.ecEmeralds > 0 ? " (check E-Chest)" : "");
        }
        if (totEm >= 6 && STATE.selfArmorTier < 3) {
            return "Spend 6 Em -> Buy Diamond Armor";
        }
        if (totEm >= 4 && STATE.ownBedAlive && STATE.matchPhase == CoachMatchState.PHASE_MIDGAME) {
            return "Spend 4 Em -> Pearl/Pots OR Obby";
        }
        if (STATE.ownBedAlive && STATE.activeTrapCount == 0 && totDia >= trapCost) {
            return "Spend 1 Dia -> Buy Miner Fatigue Trap ASAP";
        }
        if (!STATE.teamHasSharpness && totDia >= sharpCost) {
            return "Spend " + sharpCost + " Dia -> Buy Sharpness";
        }
        if (protCost > 0 && totDia >= protCost) {
            return "Spend " + protCost + " Dia -> Buy Prot " + tierRoman(STATE.teamProtLevel + 1);
        }
        if (STATE.gold >= 12 && STATE.selfArmorTier < 2) {
            return "Spend 12g -> Buy Iron Armor";
        }
        if (STATE.gold >= 3 && STATE.gappleCount == 0) {
            return "Spend 3g -> Grab Golden Apple";
        }
        return "Bank loot at Base (" + STATE.diamonds + "d " + STATE.emeralds + "e " + STATE.gold + "g)";
    }

    private static int nextProtCost(int queue, int curLvl) {
        if (curLvl >= 4) return -1;
        if (queue == CoachMatchState.QUEUE_1S_2S) {
            return (curLvl == 0) ? 2 : (curLvl == 1 ? 4 : (curLvl == 2 ? 8 : 16));
        }
        return (curLvl == 0) ? 5 : (curLvl == 1 ? 10 : (curLvl == 2 ? 20 : 30));
    }

    private static ActionCandidate applyHysteresis(List<ActionCandidate> sorted, long now) {
        ActionCandidate top = sorted.get(0);
        if (lockedActionId.isEmpty() || (now - lockedActionMs) >= 2500L) {
            lockedActionId = top.id;
            lockedActionScore = top.score;
            lockedActionMs = now;
            return top;
        }
        if (top.id.equals(lockedActionId) || top.score >= lockedActionScore + 18.0D) {
            lockedActionId = top.id;
            lockedActionScore = top.score;
            lockedActionMs = now;
            return top;
        }
        for (int i = 0; i < sorted.size(); i++) {
            if (sorted.get(i).id.equals(lockedActionId)) {
                return sorted.get(i);
            }
        }
        lockedActionId = top.id;
        lockedActionScore = top.score;
        lockedActionMs = now;
        return top;
    }

    private static void formatMacroOutput(HitJumpConfig c, ActionCandidate primary, ActionCandidate alt) {
        String voicePrefix = "";
        if (c.coachCommentaryLevel >= 3) {
            if (c.coachPersonality == 1 && c.coachPlaystyle == 1) voicePrefix = "\u00A77[Clean] ";
            else if (c.coachPersonality == 2) voicePrefix = "\u00A7b> ";
            else voicePrefix = "\u00A7b[MACRO] ";
        }

        String mainLine = voicePrefix + "\u00A7f" + primary.directive;
        if (c.coachCommentaryLevel >= 4 && !primary.why.isEmpty()) {
            mainLine += " \u00A77(" + primary.why + ")";
        }
        lastMacroLine = mainLine;
        STATE.hudMacroLines.add(mainLine);

        if (alt != null && c.coachOrLevel >= 1 && c.coachCommentaryLevel >= 2) {
            String orText = "\u00A77OR: \u00A7e" + alt.directive;
            lastOrLine = orText;
            STATE.hudMacroLines.add(orText);
        } else {
            lastOrLine = "";
        }

        if (c.coachCommentaryLevel >= 3 && !STATE.topThreatTeam.isEmpty()) {
            CoachMatchState.TeamInfo tt = STATE.getTeam(STATE.topThreatTeam);
            if (tt != null && tt.threatScore >= 40) {
                STATE.hudMacroLines.add("\u00A77Top Threat: " + tt.formattedName() + " \u00A77(" + tt.threatScore + "/100)");
            }
        }
    }

    private static void buildExplainCard(ActionCandidate primary, ActionCandidate alt, ActionCandidate alt2) {
        STATE.hudExplainLines.add("\u00A7d\u00A7l[WHY & OR TRADE-OFFS] \u00A77(" + primary.confidence + ")");
        STATE.hudExplainLines.add("\u00A7aBest: \u00A7f" + primary.directive);
        STATE.hudExplainLines.add("\u00A77Why: " + primary.why);
        if (alt != null) {
            STATE.hudExplainLines.add("\u00A7eOR 1: \u00A7f" + alt.directive + " \u00A77(" + alt.why + ")");
        }
        if (alt2 != null) {
            STATE.hudExplainLines.add("\u00A7bOR 2: \u00A7f" + alt2.directive);
        }
    }

    // ---------- Helpers ----------

    private static CoachMatchState.TeamInfo selectBestRushTarget(long now, int queue) {
        // Check active DC / Defender Down window first
        for (int i = 0; i < STATE.opportunities.size(); i++) {
            CoachMatchState.OpportunityWindow w = STATE.opportunities.get(i);
            if (("KILL_DC".equals(w.type) || "DEFENDER_DOWN".equals(w.type) || "TEAM_DC".equals(w.type))
                    && w.team != null && !w.team.isEmpty()) {
                CoachMatchState.TeamInfo ti = STATE.getTeam(w.team);
                if (ti != null && !ti.isOwnTeam && !ti.eliminated) return ti;
            }
        }
        if (!STATE.topThreatTeam.isEmpty()) {
            CoachMatchState.TeamInfo top = STATE.getTeam(STATE.topThreatTeam);
            if (top != null && !top.eliminated) return top;
        }
        for (CoachMatchState.TeamInfo ti : STATE.teams.values()) {
            if (ti.present && !ti.isOwnTeam && !ti.eliminated) return ti;
        }
        return null;
    }

    private static CoachMatchState.GeneratorNode findBestDiamondGen(long now) {
        CoachMatchState.GeneratorNode best = null;
        double bestScore = -1.0E9D;
        for (int i = 0; i < STATE.generators.size(); i++) {
            CoachMatchState.GeneratorNode g = STATE.generators.get(i);
            if (g.isEmerald) continue;
            double dx = g.x - STATE.selfX, dz = g.z - STATE.selfZ;
            double dist = Math.sqrt(dx * dx + dz * dz);
            double untouchedSec = (now - g.lastVisitedMs) / 1000.0D;
            double score = untouchedSec * 1.5D - dist;
            if (score > bestScore) {
                bestScore = score;
                best = g;
            }
        }
        return best;
    }

    private static CoachMatchState.TeamInfo findBestFreeBase() {
        CoachMatchState.TeamInfo best = null;
        long latestElim = -1L;
        for (CoachMatchState.TeamInfo ti : STATE.teams.values()) {
            if (ti.present && !ti.isOwnTeam && ti.eliminated) {
                if (ti.eliminatedAtMs >= latestElim) {
                    latestElim = ti.eliminatedAtMs;
                    best = ti;
                }
            }
        }
        return best;
    }

    private static boolean hasActiveTeamWindow(String team, String t1, String t2, String t3) {
        for (int i = 0; i < STATE.opportunities.size(); i++) {
            CoachMatchState.OpportunityWindow w = STATE.opportunities.get(i);
            if (team.equals(w.team) && (t1.equals(w.type) || t2.equals(w.type) || t3.equals(w.type))) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasAnyWindowType(String type) {
        for (int i = 0; i < STATE.opportunities.size(); i++) {
            if (type.equals(STATE.opportunities.get(i).type)) return true;
        }
        return false;
    }

    private static double scoreFormula(double wO, double wS, double wR, double wI, double wC,
                                       double o, double s, double r, double imp, double c) {
        return wO * o + wS * s + wR * r + wI * imp - wC * c;
    }

    private static String tierRoman(int t) {
        if (t >= 4) return "IV";
        if (t == 3) return "III";
        if (t == 2) return "II";
        return "I";
    }

    private static boolean isSkippable(Class<?> cls) {
        if (cls == null) return true;
        String n = cls.getName();
        return n.startsWith("java.") || n.startsWith("javax.") || n.startsWith("jdk.") || n.startsWith("sun.")
                || n.startsWith("com.google.") || n.startsWith("org.apache.") || n.startsWith("io.netty.")
                || n.startsWith("it.unimi.") || n.startsWith("org.lwjgl.") || n.startsWith("org.slf4j.");
    }
}
