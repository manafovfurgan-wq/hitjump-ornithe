package com.example.hitjump;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CoachSensors {
    private static final String[] FAST_32_SIDE_MAPS = {
            "lighthouse", "solace", "hollow", "orchestra", "arcade", "aqil", "yue", "crypt"
    };
    private static final String[] DIAG_48_MAPS = {
            "speedway", "airshow", "pernicious", "rooftop", "siege", "sky rise", "skyrise"
    };

    private static int tickCounter = 0;
    private static Object lastWorldRef = null;

    // Reflection caches
    private static boolean sbSearched = false;
    private static Field worldSbField = null;
    private static Method sbGetObjSlotMethod = null;
    private static Method sbGetSortedScoresMethod = null;
    private static Method sbGetPlayerTeamMethod = null;
    private static Method objGetDisplayNameMethod = null;
    private static Method scoreGetNameMethod = null;
    private static Method scoreGetPointsMethod = null;
    private static Method teamFormatStringMethod = null;

    private static boolean invSearched = false;
    private static Field playerInvField = null;
    private static Field invMainField = null;
    private static Field invArmorField = null;
    private static Field invSelectedField = null;

    private static boolean dwSearched = false;
    private static Field dwField = null;
    private static Method dwGetFloatMethod = null;
    private static Method dwGetStringMethod = null;
    private static Field profileField = null;
    private static Method profileGetNameMethod = null;
    private static Method entityGetInvMethod = null;
    private static Method entityGetHeldMethod = null;

    private static boolean nbtSearched = false;
    private static Field stackNbtField = null;

    private static boolean chestSearched = false;
    private static Field chestLowerInvField = null;
    private static Method invGetNameMethod = null;
    private static Method invGetSizeMethod = null;
    private static Method invGetStackMethod = null;

    private static final Map<String, Integer> belowNameHpMap = new HashMap<String, Integer>();

    public static void tick(Minecraft client, CoachMatchState state) {
        if (client == null || client.player == null || client.world == null) {
            lastWorldRef = null;
            return;
        }
        if (client.world != lastWorldRef) {
            lastWorldRef = client.world;
            state.resetMatch();
            belowNameHpMap.clear();
        }

        tickCounter++;
        long now = System.currentTimeMillis();
        HitJumpConfig config = HitJumpConfig.getInstance();

        updateSelfPositionAndHealth(client, state, now);

        // Scan inventory every 3 ticks (very cheap, keeps economy/hotbar fresh)
        if (tickCounter % 3 == 0) {
            scanSelfInventory(client.player, state);
        }

        // Cache Ender Chest when open
        if (client.screen != null && tickCounter % 4 == 0) {
            scanEnderChestScreen(client.screen, state);
        }

        // Read scoreboard + below-name HP + world entities every 5 ticks
        if (tickCounter % 5 == 0) {
            scanScoreboard(client, state, now);
            scanWorldEntities(client, state, config, now);
        }
    }

    public static void onChatMessage(String raw, CoachMatchState state) {
        if (raw == null || raw.isEmpty() || state == null) return;
        String clean = stripFormatting(raw).trim();
        if (clean.isEmpty()) return;
        String lower = clean.toLowerCase();
        long now = System.currentTimeMillis();

        // Match start detection
        if (lower.contains("protect your bed and destroy the enemy beds")
                || lower.contains("all generators have been")
                || (lower.contains("bed wars") && lower.contains("started"))) {
            state.resetMatch();
            state.inBedwarsMatch = true;
            state.matchStartMs = now;
            return;
        }

        // Match end detection
        if (lower.contains("victory!") || lower.contains("game over!") || lower.contains("1st killer")) {
            state.inBedwarsMatch = false;
            return;
        }

        // Trap triggered
        if (lower.contains("it's a trap!") || lower.contains("your trap was triggered")
                || lower.contains("miner fatigue trap was set off")
                || lower.contains("alarm trap was set off")
                || lower.contains("counter-offensive trap was set off")) {
            state.lastTrapTriggeredMs = now;
            if (state.activeTrapCount > 0) state.activeTrapCount--;
            state.addOpportunity(new CoachMatchState.OpportunityWindow(
                    "trap_triggered", "TRAP_TRIGGERED", state.ownTeam, "",
                    "TRAP TRIGGERED!", "Check bed threat vs bed trade",
                    FocusArrowsRenderer.PRIO_URGENT, HudSuiteRenderer.W_COACH_MICRO,
                    now, 9000L, true
            ));
            return;
        }

        // Team upgrade & trap purchases
        if (lower.contains("purchased ") || lower.contains("bought ")) {
            if (lower.contains("trap")) {
                state.activeTrapCount = Math.min(3, state.activeTrapCount + 1);
            } else if (lower.contains("sharpened swords") || lower.contains("sharpness")) {
                state.teamHasSharpness = true;
            } else if (lower.contains("reinforced armor")) {
                if (lower.contains("iv")) state.teamProtLevel = 4;
                else if (lower.contains("iii")) state.teamProtLevel = 3;
                else if (lower.contains("ii")) state.teamProtLevel = 2;
                else state.teamProtLevel = Math.max(1, state.teamProtLevel + 1);
            } else if (lower.contains("heal pool")) {
                state.teamHasHealPool = true;
            }
        }

        // Disconnect / Reconnect Tracker
        if (lower.endsWith("disconnected.") || lower.endsWith("disconnected") || lower.contains(" left the game")) {
            String player = extractFirstWord(clean);
            handlePlayerDisconnect(player, state, now);
            return;
        }
        if (lower.endsWith("reconnected.") || lower.endsWith("reconnected") || lower.contains(" rejoined")) {
            String player = extractFirstWord(clean);
            handlePlayerReconnect(player, state, now);
            return;
        }

        // Bed Destruction
        if (lower.contains("bed destruction") || (lower.contains("bed") && (lower.contains("destroyed") || lower.contains("broken")))) {
            handleBedDestruction(raw, clean, state, now);
            return;
        }

        // Kills & Final Kills
        if (lower.contains("was killed by") || lower.contains("was knocked into the void by")
                || lower.contains("was shot by") || lower.contains("was blown up by")
                || lower.contains("fell into the void") || lower.contains("final kill")) {
            handleKillEvent(raw, clean, lower, state, now);
        }
    }

    public static void onLocalSound(String soundName, CoachMatchState state) {
        if (soundName == null || state == null) return;
        long now = System.currentTimeMillis();
        // Filter out sounds caused by the local player's own recent action
        if (now - state.lastSelfActionSoundMs < 260L) return;

        String s = soundName.toLowerCase();
        if (s.contains("endermen.portal") || s.contains("enderman.teleport")) {
            state.addOpportunity(new CoachMatchState.OpportunityWindow(
                    "sound_pearl", "PEARL_HEARD", "", "",
                    "PEARL HEARD nearby!", "Check behind you / bed immediately",
                    FocusArrowsRenderer.PRIO_URGENT, HudSuiteRenderer.W_COACH_MICRO,
                    now, 5000L, true
            ));
        } else if (s.contains("tnt.primed") || s.contains("creeper.primed") || s.contains("game.tnt")) {
            state.addOpportunity(new CoachMatchState.OpportunityWindow(
                    "sound_tnt", "TNT_HEARD", "", "",
                    "TNT LIT nearby!", "Move off bridge / guard bed",
                    FocusArrowsRenderer.PRIO_URGENT, HudSuiteRenderer.W_COACH_MICRO,
                    now, 4500L, true
            ));
        } else if (s.contains("random.drink") || s.contains("generic.drink")) {
            state.addOpportunity(new CoachMatchState.OpportunityWindow(
                    "sound_potion", "POTION_HEARD", "", "",
                    "Potion drink heard!", "Watch for INVIS footsteps / pot rush",
                    FocusArrowsRenderer.PRIO_HIGH, HudSuiteRenderer.W_COACH_MICRO,
                    now, 6500L, true
            ));
        } else if (s.contains("ghast.fireball")) {
            state.addOpportunity(new CoachMatchState.OpportunityWindow(
                    "sound_fb", "FIREBALL_HEARD", "", "",
                    "FIREBALL launched!", "Strafe / deflect — don't bridge straight",
                    FocusArrowsRenderer.PRIO_HIGH, HudSuiteRenderer.W_COACH_MICRO,
                    now, 3200L, true
            ));
        }
    }

    // ---------- Event Handlers ----------

    private static void handlePlayerDisconnect(String player, CoachMatchState state, long now) {
        if (player == null || player.isEmpty()) return;
        CoachMatchState.EnemyProfile ep = state.enemies.get(player.toLowerCase());
        String team = (ep != null) ? ep.team : "";
        if (ep == null) {
            ep = state.getOrCreateEnemy(player, team);
        }
        ep.state = CoachMatchState.ENEMY_DISCONNECTED;
        ep.respawnUntilMs = 0L;
        ep.stateChangedMs = now;

        boolean wasMyTarget = (player.equalsIgnoreCase(state.lastKilledPlayerName) && (now - state.lastKilledPlayerMs) < 25000L)
                || (player.equalsIgnoreCase(state.lastCombatTargetName) && (now - state.lastCombatTargetMs) < 25000L);

        if (wasMyTarget) {
            if (team.isEmpty()) team = !state.lastKilledPlayerTeam.isEmpty() ? state.lastKilledPlayerTeam : state.lastCombatTargetTeam;
            String tLabel = team.isEmpty() ? player : team;
            state.addOpportunity(new CoachMatchState.OpportunityWindow(
                    "dc_" + player.toLowerCase(), "KILL_DC", team, player,
                    "YOUR KILL DC'D! (" + tLabel + ")", "Expected respawn cancelled — rush / loot gen",
                    FocusArrowsRenderer.PRIO_URGENT, HudSuiteRenderer.W_COACH_MICRO,
                    now, 14000L, true
            ));
        } else if (!team.isEmpty() && !team.equals(state.ownTeam)) {
            state.addOpportunity(new CoachMatchState.OpportunityWindow(
                    "dc_" + player.toLowerCase(), "TEAM_DC", team, player,
                    team + " player DC'd", "Fewer defenders available at " + team,
                    FocusArrowsRenderer.PRIO_HIGH, HudSuiteRenderer.W_COACH_MACRO,
                    now, 10000L, true
            ));
        }
    }

    private static void handlePlayerReconnect(String player, CoachMatchState state, long now) {
        if (player == null || player.isEmpty()) return;
        CoachMatchState.EnemyProfile ep = state.enemies.get(player.toLowerCase());
        String team = (ep != null) ? ep.team : "";
        if (ep != null) {
            ep.state = CoachMatchState.ENEMY_ALIVE;
            ep.stateChangedMs = now;
        }
        state.removeOpportunityByPrefix("dc_" + player.toLowerCase());
        if (!team.equals(state.ownTeam)) {
            String tLabel = team.isEmpty() ? player : (team + " (" + player + ")");
            state.addOpportunity(new CoachMatchState.OpportunityWindow(
                    "rejoin_" + player.toLowerCase(), "RECONNECT_AMBUSH", team, player,
                    "RECONNECTED: " + tLabel + "!", "Spawns at their base — watch flank!",
                    FocusArrowsRenderer.PRIO_URGENT, HudSuiteRenderer.W_COACH_MICRO,
                    now, 9000L, true
            ));
        }
    }

    private static void handleBedDestruction(String raw, String clean, CoachMatchState state, long now) {
        state.inBedwarsMatch = true;
        state.recentBedBreakTimes.add(now);

        String victim = "";
        String attacker = "";

        if (clean.toLowerCase().contains("your bed")) {
            victim = state.ownTeam;
            state.ownBedAlive = false;
            state.survivalModifier = true;
        } else {
            victim = findTeamMention(clean, 0);
        }

        int byIdx = clean.toLowerCase().indexOf(" by ");
        if (byIdx > 0) {
            String afterBy = clean.substring(byIdx + 4).trim();
            String killerName = extractFirstWord(afterBy);
            CoachMatchState.EnemyProfile kp = state.enemies.get(killerName.toLowerCase());
            if (kp != null && !kp.team.isEmpty()) {
                attacker = kp.team;
            } else {
                attacker = findTeamFromColorInRaw(raw, killerName);
            }
        }

        if (!victim.isEmpty()) {
            CoachMatchState.TeamInfo vt = state.getTeam(victim);
            if (vt != null) {
                vt.bedAlive = false;
                if (victim.equals(state.ownTeam)) {
                    state.ownBedAlive = false;
                    state.survivalModifier = true;
                }
            }
            if (!victim.equals(state.ownTeam)) {
                state.addOpportunity(new CoachMatchState.OpportunityWindow(
                        "bed_" + victim, "BED_BROKEN", victim, "",
                        victim + " BED GONE!", "All deaths are now Finals — hunt or rotate",
                        FocusArrowsRenderer.PRIO_HIGH, HudSuiteRenderer.W_COACH_MACRO,
                        now, 10000L, true
                ));
            } else {
                state.addOpportunity(new CoachMatchState.OpportunityWindow(
                        "own_bed_gone", "OWN_BED_GONE", victim, "",
                        "YOUR BED DESTROYED!", "Survival Mode ON — avoid bad trades",
                        FocusArrowsRenderer.PRIO_URGENT, HudSuiteRenderer.W_COACH_MICRO,
                        now, 10000L, true
                ));
            }
        }

        if (!attacker.isEmpty() && !attacker.equals(victim)) {
            CoachMatchState.TeamInfo at = state.getTeam(attacker);
            if (at != null) {
                at.bedsBroken++;
                at.lastBedBreakMs = now;
            }
        }
    }

    private static void handleKillEvent(String raw, String clean, String lower, CoachMatchState state, long now) {
        boolean isFinal = lower.contains("final kill");
        if (isFinal) state.recentFinalKillTimes.add(now);

        String victimName = extractFirstWord(clean);
        String victimTeam = findTeamFromColorInRaw(raw, victimName);
        String killerName = "";
        String killerTeam = "";

        int byIdx = lower.lastIndexOf(" by ");
        if (byIdx > 0) {
            String after = clean.substring(byIdx + 4).trim();
            killerName = extractFirstWord(after);
            killerTeam = findTeamFromColorInRaw(raw, killerName);
        }

        String myName = NickSpoofer.getRealName();
        boolean iAmKiller = (myName != null && killerName.equalsIgnoreCase(myName));
        boolean iAmVictim = (myName != null && victimName.equalsIgnoreCase(myName));

        if (!victimTeam.isEmpty() && victimTeam.equals(state.ownTeam) && !iAmVictim && !isFinal) {
            state.teammateRespawnUntilMs = now + 5000L;
        }

        if (!victimName.isEmpty() && !iAmVictim) {
            CoachMatchState.EnemyProfile vp = state.getOrCreateEnemy(victimName, victimTeam);
            if (vp != null && !vp.team.equals(state.ownTeam)) {
                if (isFinal) {
                    vp.state = CoachMatchState.ENEMY_ELIMINATED;
                    vp.respawnUntilMs = 0L;
                } else {
                    vp.state = CoachMatchState.ENEMY_RESPAWNING;
                    vp.respawnUntilMs = now + 5000L;
                }
                vp.stateChangedMs = now;

                if (iAmKiller) {
                    state.lastKilledPlayerName = victimName;
                    state.lastKilledPlayerTeam = vp.team;
                    state.lastKilledPlayerMs = now;
                    if (!isFinal && !vp.team.isEmpty()) {
                        state.addOpportunity(new CoachMatchState.OpportunityWindow(
                                "respawn_" + victimName.toLowerCase(), "DEFENDER_DOWN", vp.team, victimName,
                                vp.team + " dead -> 5s window!", "Push bed before respawn / watch spawn-prot",
                                FocusArrowsRenderer.PRIO_HIGH, HudSuiteRenderer.W_COACH_MICRO,
                                now, 5200L, true
                        ));
                    }
                }
            }
        }

        if (!killerTeam.isEmpty()) {
            CoachMatchState.TeamInfo kt = state.getTeam(killerTeam);
            if (kt != null) {
                kt.recentKills++;
                if (isFinal) kt.finalKills++;
                kt.lastKillMs = now;
                if (!victimTeam.isEmpty() && !victimTeam.equals(killerTeam)) {
                    kt.lastFightMs = now;
                    kt.lastFoughtTeam = victimTeam;
                    CoachMatchState.TeamInfo vt = state.getTeam(victimTeam);
                    if (vt != null && !killerTeam.equals(state.ownTeam) && !victimTeam.equals(state.ownTeam)) {
                        if (vt.lastFoughtTeam != null && vt.lastFoughtTeam.equals(killerTeam) && (now - vt.lastFightMs) < 25000L) {
                            state.addOpportunity(new CoachMatchState.OpportunityWindow(
                                    "crossfight_" + killerTeam + "_" + victimTeam, "CROSS_MAP_FIGHT", killerTeam, "",
                                    killerTeam + " vs " + victimTeam + " fighting!", "Mid likely FREE — exploit distraction",
                                    FocusArrowsRenderer.PRIO_NORMAL, HudSuiteRenderer.W_COACH_MACRO,
                                    now, 14000L, false
                            ));
                        }
                    }
                }
            }
        }
    }

    // ---------- Scoreboard & World Telemetry ----------

    private static void scanScoreboard(Minecraft client, CoachMatchState state, long now) {
        ensureScoreboardReflection(client.world);
        if (worldSbField == null || sbGetObjSlotMethod == null || sbGetSortedScoresMethod == null) return;

        try {
            Object sb = worldSbField.get(client.world);
            if (sb == null) return;

            // 1. Update below-name HP map (slot 2)
            belowNameHpMap.clear();
            Object belowObj = sbGetObjSlotMethod.invoke(sb, 2);
            if (belowObj != null) {
                Object bScores = sbGetSortedScoresMethod.invoke(sb, belowObj);
                if (bScores instanceof Collection) {
                    for (Object sc : (Collection) bScores) {
                        if (sc == null) continue;
                        bindScoreMethods(sc);
                        if (scoreGetNameMethod != null && scoreGetPointsMethod != null) {
                            String pn = (String) scoreGetNameMethod.invoke(sc);
                            int pts = ((Integer) scoreGetPointsMethod.invoke(sc)).intValue();
                            if (pn != null && pts > 0 && pts <= 40) {
                                belowNameHpMap.put(pn.toLowerCase(), pts);
                            }
                        }
                    }
                }
            }

            // 2. Read Sidebar (slot 1)
            Object sidebarObj = sbGetObjSlotMethod.invoke(sb, 1);
            if (sidebarObj == null) return;

            String title = "";
            if (objGetDisplayNameMethod != null) {
                Object t = objGetDisplayNameMethod.invoke(sidebarObj);
                if (t instanceof String) title = stripFormatting((String) t).trim();
            }
            boolean looksLikeBedwars = title.toLowerCase().contains("bed wars") || title.toLowerCase().contains("bedwars");

            Object scoresObj = sbGetSortedScoresMethod.invoke(sb, sidebarObj);
            if (!(scoresObj instanceof Collection)) return;

            int teamsFound = 0;
            int enemyBeds = 0;
            int aliveTeams = 0;

            for (Object sc : (Collection) scoresObj) {
                if (sc == null) continue;
                bindScoreMethods(sc);
                if (scoreGetNameMethod == null) continue;
                String entry = (String) scoreGetNameMethod.invoke(sc);
                if (entry == null) continue;

                String formatted = entry;
                if (sbGetPlayerTeamMethod != null) {
                    Object team = sbGetPlayerTeamMethod.invoke(sb, entry);
                    if (team != null) {
                        bindTeamFormatMethod(team);
                        if (teamFormatStringMethod != null) {
                            Object r = teamFormatStringMethod.invoke(team, entry);
                            if (r instanceof String) formatted = (String) r;
                        }
                    }
                }
                String clean = stripFormatting(formatted).trim();
                String lower = clean.toLowerCase();

                // Map line (some servers show "Map: Lighthouse")
                if (lower.startsWith("map:")) {
                    updateMapArchetype(clean.substring(4).trim(), state);
                }

                // Event timer line (e.g., "Diamond II in 3:24", "Emerald II in 1:05", "Bed Gone in 0:50")
                if (lower.contains("diamond ii") || lower.contains("diamond iii")
                        || lower.contains("emerald ii") || lower.contains("emerald iii")
                        || lower.contains("bed gone") || lower.contains("bed destruction")
                        || lower.contains("sudden death")) {
                    parseEventCountdown(clean, lower, state, now);
                }

                // Team status row (e.g., "R Red ✔ YOU", "B Blue 2", "G Green ✘")
                String tKey = CoachMatchState.normalizeTeamName(clean);
                if (!tKey.isEmpty() && (clean.contains(":") || clean.contains("\u2714") || clean.contains("\u2713")
                        || clean.contains("\u2718") || clean.contains("\u2717") || lower.contains("you")
                        || clean.matches("^[A-Z]\\s+[A-Za-z]+.*"))) {
                    CoachMatchState.TeamInfo ti = state.getTeam(tKey);
                    if (ti != null) {
                        teamsFound++;
                        ti.present = true;
                        boolean isOwn = lower.contains("you");
                        if (isOwn) {
                            ti.isOwnTeam = true;
                            state.ownTeam = tKey;
                        }

                        boolean hasCheck = clean.contains("\u2714") || clean.contains("\u2713") || formatted.contains("\u00A7a");
                        boolean hasCross = clean.contains("\u2718") || clean.contains("\u2717") || lower.contains("elim");
                        int digitCount = extractTrailingNumber(clean);

                        if (hasCross && digitCount <= 0) {
                            ti.bedAlive = false;
                            ti.aliveCount = 0;
                            if (!ti.eliminated) {
                                ti.eliminated = true;
                                ti.eliminatedAtMs = now;
                            }
                        } else if (digitCount > 0) {
                            ti.bedAlive = false;
                            ti.aliveCount = digitCount;
                            ti.eliminated = false;
                            aliveTeams++;
                        } else if (hasCheck) {
                            ti.bedAlive = true;
                            ti.eliminated = false;
                            if (ti.aliveCount <= 0) ti.aliveCount = 1;
                            aliveTeams++;
                            if (!isOwn) enemyBeds++;
                        }

                        if (isOwn) {
                            state.ownBedAlive = ti.bedAlive;
                            if (!ti.bedAlive) state.survivalModifier = true;
                        }
                    }
                }
            }

            if (looksLikeBedwars && teamsFound >= 2) {
                if (!state.inBedwarsMatch) {
                    state.inBedwarsMatch = true;
                    state.matchStartMs = now;
                }
                state.enemyBedsAliveCount = enemyBeds;
                state.aliveTeamsCount = aliveTeams;
                if (teamsFound == 2) state.detectedQueue = CoachMatchState.QUEUE_4V4;
                else if (teamsFound == 4) state.detectedQueue = CoachMatchState.QUEUE_3S_4S;
                else state.detectedQueue = CoachMatchState.QUEUE_1S_2S;
            }
        } catch (Throwable ignored) {
        }
    }

    private static void parseEventCountdown(String clean, String lower, CoachMatchState state, long now) {
        state.nextEventName = clean;
        int colon = clean.lastIndexOf(':');
        if (colon > 0 && colon + 2 < clean.length()) {
            try {
                int mins = parseRightInt(clean.substring(0, colon));
                int secs = parseLeftInt(clean.substring(colon + 1));
                if (mins >= 0 && secs >= 0 && secs < 60) {
                    state.nextEventSeconds = mins * 60 + secs;
                }
            } catch (Throwable ignored) {}
        }

        if (lower.contains("diamond ii")) {
            state.diamondTier = 1; state.emeraldTier = 1;
        } else if (lower.contains("emerald ii")) {
            state.diamondTier = Math.max(2, state.diamondTier); state.emeraldTier = 1;
        } else if (lower.contains("diamond iii")) {
            state.diamondTier = Math.max(2, state.diamondTier); state.emeraldTier = Math.max(2, state.emeraldTier);
        } else if (lower.contains("emerald iii")) {
            state.diamondTier = 3; state.emeraldTier = Math.max(2, state.emeraldTier);
        } else if (lower.contains("bed gone") || lower.contains("bed destruction") || lower.contains("sudden death")) {
            state.diamondTier = 3; state.emeraldTier = 3;
        }

        if (state.nextDiamondDropMs <= now) {
            state.nextDiamondDropMs = now + state.getDiamondIntervalSec() * 1000L;
        }
        if (state.nextEmeraldDropMs <= now) {
            state.nextEmeraldDropMs = now + state.getEmeraldIntervalSec() * 1000L;
        }
    }

    private static void updateMapArchetype(String map, CoachMatchState state) {
        if (map == null || map.isEmpty()) return;
        state.mapName = map;
        String lower = map.toLowerCase();
        for (int i = 0; i < FAST_32_SIDE_MAPS.length; i++) {
            if (lower.contains(FAST_32_SIDE_MAPS[i])) {
                state.rushArchetype = "Fast 32-Block Side Rush";
                state.recommendedStartBlocks = 32;
                return;
            }
        }
        for (int i = 0; i < DIAG_48_MAPS.length; i++) {
            if (lower.contains(DIAG_48_MAPS[i])) {
                state.rushArchetype = "48-Block Diagonal/Dia Rush";
                state.recommendedStartBlocks = 48;
                return;
            }
        }
        state.rushArchetype = "48-Block Side Rush";
        state.recommendedStartBlocks = 48;
    }

    private static void updateSelfPositionAndHealth(Minecraft client, CoachMatchState state, long now) {
        Object player = client.player;
        HitJumpMod.ensureEntityMotionFields(player);
        ensureDataWatcherFields(player);

        if (HitJumpMod.entityXField != null) {
            try {
                state.selfX = HitJumpMod.entityXField.getDouble(player);
                state.selfY = HitJumpMod.entityYField.getDouble(player);
                state.selfZ = HitJumpMod.entityZField.getDouble(player);
                if (!state.hasHomePos && state.inBedwarsMatch) {
                    state.homeX = state.selfX;
                    state.homeY = state.selfY;
                    state.homeZ = state.selfZ;
                    state.hasHomePos = true;
                }
                if (state.hasHomePos) {
                    double dx = state.selfX - state.homeX;
                    double dz = state.selfZ - state.homeZ;
                    state.distToHome = Math.sqrt(dx * dx + dz * dz);
                }
            } catch (Throwable ignored) {}
        }

        if (dwField != null && dwGetFloatMethod != null) {
            try {
                Object dw = dwField.get(player);
                if (dw != null) {
                    state.selfHp = ((Float) dwGetFloatMethod.invoke(dw, 6)).floatValue();
                    state.selfAbsorption = ((Float) dwGetFloatMethod.invoke(dw, 17)).floatValue();
                }
            } catch (Throwable ignored) {}
        }

        if (HitJumpMod.getHurtTime(player) > 0) {
            state.lastCombatMs = now;
        }
        state.inCombat = (now - state.lastCombatMs) < 3500L;
    }

    private static void scanWorldEntities(Minecraft client, CoachMatchState state, HitJumpConfig config, long now) {
        Object player = client.player;
        Class<?> playerBase = HitJumpMod.getPlayerBaseClass(player);
        Class<?> livingBase = HitJumpMod.getLivingBaseClass(player);
        ensureDataWatcherFields(player);

        List<?> entities = getLoadedEntities(client);
        if (entities == null || entities.isEmpty()) return;

        // Clear transient visibility flags
        for (CoachMatchState.EnemyProfile ep : state.enemies.values()) {
            ep.visibleNow = false;
        }
        state.nearestEnemy = null;
        state.visibleEnemiesWithin16m = 0;
        state.visibleTeammatesNearHome = 0;
        state.visibleTeammatesAtDia = 0;
        state.visibleTeammatesAtMid = 0;
        double closestEnemyDist = 9999.0D;

        boolean allowEnemyInspection = !config.coachStrictSafeMode;

        for (int i = 0; i < entities.size(); i++) {
            Object ent;
            try { ent = entities.get(i); } catch (Throwable ignored) { break; }
            if (ent == null || ent == player || HitJumpMod.isEntityDead(ent)) continue;

            double ex, ey, ez;
            try {
                ex = HitJumpMod.entityXField.getDouble(ent);
                ey = HitJumpMod.entityYField.getDouble(ent);
                ez = HitJumpMod.entityZField.getDouble(ent);
            } catch (Throwable ignored) { continue; }

            double dx = ex - state.selfX, dy = ey - state.selfY, dz = ez - state.selfZ;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);

            boolean isPlayer = (playerBase != null && playerBase.isInstance(ent));
            if (isPlayer) {
                String pName = getProfileName(ent);
                if (pName == null || pName.isEmpty() || pName.startsWith("[")) continue;
                String pTeam = getTeamFromScoreboard(client.world, pName);

                // Teammate tracking
                if (!state.ownTeam.isEmpty() && state.ownTeam.equals(pTeam)) {
                    if (state.hasHomePos) {
                        double hdx = ex - state.homeX, hdz = ez - state.homeZ;
                        if (hdx * hdx + hdz * hdz < 22.0D * 22.0D) state.visibleTeammatesNearHome++;
                    }
                    double centerDist = Math.sqrt(ex * ex + ez * ez);
                    if (centerDist < 26.0D) state.visibleTeammatesAtMid++;
                    for (int g = 0; g < state.generators.size(); g++) {
                        CoachMatchState.GeneratorNode gn = state.generators.get(g);
                        if (!gn.isEmerald) {
                            double gdx = ex - gn.x, gdz = ez - gn.z;
                            if (gdx * gdx + gdz * gdz < 14.0D * 14.0D) state.visibleTeammatesAtDia++;
                        }
                    }
                    continue;
                }

                if (!allowEnemyInspection) continue;

                CoachMatchState.EnemyProfile ep = state.getOrCreateEnemy(pName, pTeam);
                if (ep == null) continue;
                ep.visibleNow = true;
                ep.state = CoachMatchState.ENEMY_ALIVE;
                ep.lastX = ex; ep.lastY = ey; ep.lastZ = ez;
                ep.lastDist = dist;
                ep.lastSeenMs = now;

                Integer belowHp = belowNameHpMap.get(pName.toLowerCase());
                if (belowHp != null && belowHp.intValue() > 0) {
                    ep.lastHp = belowHp.intValue();
                } else {
                    float dwHp = readEntityFloatDw(ent, 6);
                    if (dwHp > 0.0F) ep.lastHp = dwHp;
                }

                inspectEnemyEquipment(ent, ep, state);

                if (dist <= 16.0D) {
                    state.visibleEnemiesWithin16m++;
                    if (dist <= 8.0D) state.lastCombatMs = now;
                }
                if (dist < closestEnemyDist) {
                    closestEnemyDist = dist;
                    state.nearestEnemy = ep;
                }

                if (HitJumpMod.getHurtTime(ent) > 0 && dist <= 7.0D) {
                    state.lastCombatMs = now;
                    state.lastCombatTargetName = pName;
                    state.lastCombatTargetTeam = pTeam;
                    state.lastCombatTargetMs = now;
                    ep.engagementsWithSelf++;
                }

                // Update Team last-seen & mid presence
                CoachMatchState.TeamInfo ti = state.getTeam(pTeam);
                if (ti != null) {
                    ti.lastSeenX = ex; ti.lastSeenY = ey; ti.lastSeenZ = ez;
                    ti.lastSeenMs = now;
                    ti.lastSeenDir = cardinalDir(ex - state.selfX, ez - state.selfZ);
                    if (ep.armorTier >= 3 || ep.swordTier >= 3) ti.spottedDiaGear = true;
                    if (Math.sqrt(ex * ex + ez * ez) < 25.0D) ep.timesSeenAtMid++;
                    if (state.hasHomePos) {
                        double hdx = ex - state.homeX, hdz = ez - state.homeZ;
                        if (hdx * hdx + hdz * hdz < 24.0D * 24.0D) ti.basePressures++;
                    }
                }
                continue;
            }

            // Generator Hologram ArmorStand scanner (Spawns in Xs)
            if (livingBase != null && livingBase.isInstance(ent)) {
                String tag = getEntityCustomName(ent);
                if (tag != null && !tag.isEmpty()) {
                    String cleanTag = stripFormatting(tag).toLowerCase();
                    if (cleanTag.contains("spawns in") && cleanTag.contains("second")) {
                        int secs = extractFirstInt(cleanTag);
                        if (secs > 0 && secs <= 80) {
                            boolean isEm = (Math.sqrt(ex * ex + ez * ez) < 34.0D);
                            syncGeneratorNode(state, isEm, ex, ey, ez, secs, now);
                        }
                    }
                }
            }
        }
    }

    private static void syncGeneratorNode(CoachMatchState state, boolean isEm, double x, double y, double z, int secs, long now) {
        CoachMatchState.GeneratorNode match = null;
        for (int i = 0; i < state.generators.size(); i++) {
            CoachMatchState.GeneratorNode g = state.generators.get(i);
            double dx = g.x - x, dz = g.z - z;
            if (dx * dx + dz * dz < 16.0D) {
                match = g;
                break;
            }
        }
        if (match == null) {
            match = new CoachMatchState.GeneratorNode(isEm, x, y, z);
            match.dirLabel = isEm ? "Mid" : cardinalDir(x - state.selfX, z - state.selfZ);
            match.lastVisitedMs = now;
            state.generators.add(match);
        }
        match.lastSyncedMs = now;
        match.nextSpawnMs = now + secs * 1000L;
        if (isEm) state.nextEmeraldDropMs = match.nextSpawnMs;
        else state.nextDiamondDropMs = match.nextSpawnMs;

        double dx = x - state.selfX, dz = z - state.selfZ;
        if (dx * dx + dz * dz < 16.0D) {
            match.lastVisitedMs = now;
        }
    }

    private static void inspectEnemyEquipment(Object ent, CoachMatchState.EnemyProfile ep, CoachMatchState state) {
        ep.armorTier = 0;
        ep.totalProt = 0;
        ep.hasFeatherFalling = false;
        ep.swordTier = 0;
        ep.sharpLevel = 0;
        ep.holdingFireball = false;
        ep.holdingBow = false;
        ep.holdingPearl = false;
        ep.holdingKbStick = false;

        if (entityGetInvMethod != null) {
            try {
                Object res = entityGetInvMethod.invoke(ent);
                if (res instanceof Object[]) {
                    Object[] arr = (Object[]) res;
                    int start = Math.max(0, arr.length - 4);
                    for (int i = start; i < arr.length; i++) {
                        Object st = arr[i];
                        if (st == null) continue;
                        String s = st.toString().toLowerCase();
                        int tier = parseArmorTier(s);
                        if (tier > ep.armorTier) ep.armorTier = tier;
                        ep.totalProt += getEnchantLevel(st, 0);
                        if (getEnchantLevel(st, 2) > 0) ep.hasFeatherFalling = true;
                    }
                }
            } catch (Throwable ignored) {}
        }

        if (entityGetHeldMethod != null) {
            try {
                Object held = entityGetHeldMethod.invoke(ent);
                if (held != null) {
                    String s = held.toString().toLowerCase();
                    ep.swordTier = parseSwordTier(s);
                    ep.sharpLevel = getEnchantLevel(held, 16);
                    if (s.contains("fireball")) ep.holdingFireball = true;
                    if (s.contains("item.bow")) ep.holdingBow = true;
                    if (s.contains("enderpearl")) ep.holdingPearl = true;
                    if (s.contains("item.stick") && getEnchantLevel(held, 19) > 0) ep.holdingKbStick = true;
                }
            } catch (Throwable ignored) {}
        }
    }

    private static void scanSelfInventory(Object player, CoachMatchState state) {
        ensureInventoryFields(player);
        if (playerInvField == null || invMainField == null) return;
        try {
            Object inv = playerInvField.get(player);
            if (inv == null) return;
            Object[] main = (Object[]) invMainField.get(inv);
            Object[] armor = (invArmorField != null) ? (Object[]) invArmorField.get(inv) : null;
            if (invSelectedField != null) state.selectedSlot = invSelectedField.getInt(inv);

            state.iron = 0; state.gold = 0; state.diamonds = 0; state.emeralds = 0;
            state.woolCount = 0; state.totalBlocks = 0; state.gappleCount = 0;
            state.gappleInHotbar = false; state.fireballCount = 0; state.pearlCount = 0; state.tntCount = 0;
            state.hasPickaxe = false; state.hasAxe = false; state.hasShears = false;
            state.pickOrAxeInHotbar = false;
            state.selfSwordTier = 0; state.selfSharpLevel = 0;

            int hotbarFilled = 0;
            if (main != null) {
                for (int i = 0; i < main.length; i++) {
                    Object st = main[i];
                    if (st == null) continue;
                    boolean inHotbar = (i < 9);
                    if (inHotbar) hotbarFilled++;

                    String str = st.toString().toLowerCase();
                    int cnt = parseStackCount(str);

                    if (str.contains("ingotiron")) state.iron += cnt;
                    else if (str.contains("ingotgold")) state.gold += cnt;
                    else if (str.contains("item.diamond@")) state.diamonds += cnt;
                    else if (str.contains("item.emerald@")) state.emeralds += cnt;
                    else if (str.contains("tile.cloth")) { state.woolCount += cnt; state.totalBlocks += cnt; }
                    else if (str.contains("tile.wood") || str.contains("whitestone") || str.contains("clay") || str.contains("obsidian")) {
                        state.totalBlocks += cnt;
                    } else if (str.contains("applegold")) {
                        state.gappleCount += cnt;
                        if (inHotbar) state.gappleInHotbar = true;
                    } else if (str.contains("fireball")) state.fireballCount += cnt;
                    else if (str.contains("enderpearl")) state.pearlCount += cnt;
                    else if (str.contains("tile.tnt")) state.tntCount += cnt;
                    else if (str.contains("pickaxe")) {
                        state.hasPickaxe = true;
                        if (inHotbar) state.pickOrAxeInHotbar = true;
                    } else if (str.contains("hatchet")) {
                        state.hasAxe = true;
                        if (inHotbar) state.pickOrAxeInHotbar = true;
                    } else if (str.contains("shears")) state.hasShears = true;

                    int sw = parseSwordTier(str);
                    if (sw >= state.selfSwordTier && str.contains("sword")) {
                        state.selfSwordTier = sw;
                        int sh = getEnchantLevel(st, 16);
                        if (sh > state.selfSharpLevel) state.selfSharpLevel = sh;
                    }
                }
            }
            state.hotbarFull = (hotbarFilled >= 9);

            state.selfArmorTier = 0; state.selfTotalProt = 0; state.selfHasFeatherFalling = false;
            if (armor != null) {
                for (int i = 0; i < armor.length; i++) {
                    Object st = armor[i];
                    if (st == null) continue;
                    String str = st.toString().toLowerCase();
                    int tier = parseArmorTier(str);
                    if (tier > state.selfArmorTier) state.selfArmorTier = tier;
                    state.selfTotalProt += getEnchantLevel(st, 0);
                    if (getEnchantLevel(st, 2) > 0) state.selfHasFeatherFalling = true;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void scanEnderChestScreen(Screen screen, CoachMatchState state) {
        if (screen == null) return;
        try {
            if (!chestSearched) {
                for (Field f : screen.getClass().getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                    Class<?> ft = f.getType();
                    if (!ft.isInterface() || isSkippableClass(ft)) continue;
                    Method getName = null, getSize = null, getStack = null;
                    for (Method m : ft.getMethods()) {
                        Class<?>[] p = m.getParameterTypes();
                        if (p.length == 0 && m.getReturnType() == String.class && !"toString".equals(m.getName())) getName = m;
                        else if (p.length == 0 && m.getReturnType() == int.class) getSize = m;
                        else if (p.length == 1 && p[0] == int.class && !m.getReturnType().isPrimitive() && !isSkippableClass(m.getReturnType())) getStack = m;
                    }
                    if (getName != null && getSize != null && getStack != null) {
                        f.setAccessible(true);
                        Object inv = f.get(screen);
                        if (inv != null) {
                            String nm = String.valueOf(getName.invoke(inv)).toLowerCase();
                            if (nm.contains("ender")) {
                                chestLowerInvField = f;
                                invGetNameMethod = getName;
                                invGetSizeMethod = getSize;
                                invGetStackMethod = getStack;
                                chestSearched = true;
                                break;
                            }
                        }
                    }
                }
            }
            if (chestLowerInvField != null && chestLowerInvField.getDeclaringClass().isInstance(screen)) {
                Object inv = chestLowerInvField.get(screen);
                if (inv == null) return;
                String nm = String.valueOf(invGetNameMethod.invoke(inv)).toLowerCase();
                if (!nm.contains("ender")) return;
                int size = Math.min(27, ((Integer) invGetSizeMethod.invoke(inv)).intValue());
                int iCnt = 0, gCnt = 0, dCnt = 0, eCnt = 0;
                for (int s = 0; s < size; s++) {
                    Object st = invGetStackMethod.invoke(inv, s);
                    if (st == null) continue;
                    String str = st.toString().toLowerCase();
                    int cnt = parseStackCount(str);
                    if (str.contains("ingotiron")) iCnt += cnt;
                    else if (str.contains("ingotgold")) gCnt += cnt;
                    else if (str.contains("item.diamond@")) dCnt += cnt;
                    else if (str.contains("item.emerald@")) eCnt += cnt;
                }
                state.ecIron = iCnt;
                state.ecGold = gCnt;
                state.ecDiamonds = dCnt;
                state.ecEmeralds = eCnt;
            }
        } catch (Throwable ignored) {
        }
    }

    // ---------- Helpers ----------

    private static int parseStackCount(String stackToStr) {
        int xIdx = stackToStr.indexOf('x');
        if (xIdx > 0 && xIdx <= 3) {
            try { return Integer.parseInt(stackToStr.substring(0, xIdx)); } catch (Throwable ignored) {}
        }
        return 1;
    }

    private static int parseArmorTier(String s) {
        if (s.contains("diamond")) return 3;
        if (s.contains("iron")) return 2;
        if (s.contains("chain")) return 1;
        return 0;
    }

    private static int parseSwordTier(String s) {
        if (!s.contains("sword")) return 0;
        if (s.contains("diamond")) return 3;
        if (s.contains("iron")) return 2;
        if (s.contains("stone")) return 1;
        return 0;
    }

    private static int getEnchantLevel(Object stack, int targetId) {
        if (stack == null) return 0;
        ensureNbtField(stack);
        if (stackNbtField == null) return 0;
        try {
            Object nbt = stackNbtField.get(stack);
            if (nbt == null) return 0;
            String s = nbt.toString();
            int start = s.indexOf("ench:[");
            if (start < 0) return 0;
            int end = s.indexOf(']', start + 6);
            if (end <= start) return 0;
            String list = s.substring(start + 6, end);
            int pos = 0;
            while (pos < list.length()) {
                int o = list.indexOf('{', pos);
                if (o < 0) break;
                int c = list.indexOf('}', o);
                if (c < 0) break;
                String e = list.substring(o + 1, c);
                if (parseTagNum(e, "id:") == targetId) return Math.max(0, parseTagNum(e, "lvl:"));
                pos = c + 1;
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    private static int parseTagNum(String entry, String key) {
        int idx = entry.indexOf(key);
        if (idx < 0) return -1;
        int i = idx + key.length(), val = 0;
        boolean found = false;
        while (i < entry.length()) {
            char ch = entry.charAt(i);
            if (ch >= '0' && ch <= '9') { val = val * 10 + (ch - '0'); found = true; i++; }
            else break;
        }
        return found ? val : -1;
    }

    private static String cardinalDir(double dx, double dz) {
        double ang = Math.toDegrees(Math.atan2(dz, dx));
        if (ang < 0) ang += 360.0D;
        if (ang >= 337.5 || ang < 22.5) return "E";
        if (ang < 67.5) return "SE";
        if (ang < 112.5) return "S";
        if (ang < 157.5) return "SW";
        if (ang < 202.5) return "W";
        if (ang < 247.5) return "NW";
        if (ang < 292.5) return "N";
        return "NE";
    }

    private static String getTeamFromScoreboard(Object world, String playerName) {
        if (world == null || playerName == null || worldSbField == null || sbGetPlayerTeamMethod == null) return "";
        try {
            Object sb = worldSbField.get(world);
            if (sb == null) return "";
            Object team = sbGetPlayerTeamMethod.invoke(sb, playerName);
            if (team == null) return "";
            bindTeamFormatMethod(team);
            if (teamFormatStringMethod != null) {
                Object formatted = teamFormatStringMethod.invoke(team, "");
                if (formatted instanceof String) {
                    String s = (String) formatted;
                    for (int i = 0; i < s.length() - 1; i++) {
                        if (s.charAt(i) == '\u00A7') {
                            String tk = CoachMatchState.teamFromColorCode(s.charAt(i + 1));
                            if (!tk.isEmpty()) return tk;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return "";
    }

    private static String findTeamMention(String text, int startIdx) {
        if (text == null || startIdx >= text.length()) return "";
        String sub = text.substring(startIdx).toLowerCase();
        int bestPos = Integer.MAX_VALUE;
        String best = "";
        for (int i = 0; i < CoachMatchState.TEAM_KEYS.length; i++) {
            int p = sub.indexOf(CoachMatchState.TEAM_KEYS[i].toLowerCase());
            if (p >= 0 && p < bestPos) {
                bestPos = p;
                best = CoachMatchState.TEAM_KEYS[i];
            }
        }
        return best;
    }

    private static String findTeamFromColorInRaw(String raw, String name) {
        if (raw == null || name == null || name.isEmpty()) return "";
        int idx = raw.indexOf(name);
        if (idx >= 2) {
            for (int i = idx - 2; i >= Math.max(0, idx - 6); i--) {
                if (raw.charAt(i) == '\u00A7' && i + 1 < raw.length()) {
                    String tk = CoachMatchState.teamFromColorCode(raw.charAt(i + 1));
                    if (!tk.isEmpty()) return tk;
                }
            }
        }
        return "";
    }

    private static String extractFirstWord(String s) {
        if (s == null) return "";
        String t = s.trim();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_') sb.append(c);
            else if (sb.length() > 0) break;
        }
        return sb.toString();
    }

    private static int extractTrailingNumber(String s) {
        int val = -1;
        for (int i = s.length() - 1; i >= 0; i--) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') { val = c - '0'; break; }
        }
        return val;
    }

    private static int extractFirstInt(String s) {
        int val = 0; boolean found = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') { val = val * 10 + (c - '0'); found = true; }
            else if (found) break;
        }
        return found ? val : -1;
    }

    private static int parseRightInt(String s) {
        int end = s.length() - 1;
        while (end >= 0 && (s.charAt(end) < '0' || s.charAt(end) > '9')) end--;
        if (end < 0) return -1;
        int start = end;
        while (start > 0 && s.charAt(start - 1) >= '0' && s.charAt(start - 1) <= '9') start--;
        return Integer.parseInt(s.substring(start, end + 1));
    }

    private static int parseLeftInt(String s) {
        int i = 0;
        while (i < s.length() && (s.charAt(i) < '0' || s.charAt(i) > '9')) i++;
        int start = i;
        while (i < s.length() && s.charAt(i) >= '0' && s.charAt(i) <= '9') i++;
        if (i <= start) return -1;
        return Integer.parseInt(s.substring(start, i));
    }

    public static String stripFormatting(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u00A7' && i + 1 < text.length()) i++;
            else sb.append(c);
        }
        return sb.toString();
    }

    // ---------- Reflection Initialization ----------

    private static void ensureInventoryFields(Object player) {
        if (invSearched || player == null) return;
        invSearched = true;
        Class<?> playerBase = HitJumpMod.getPlayerBaseClass(player);
        if (playerBase == null) return;
        try {
            for (Field f : playerBase.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive() || isSkippableClass(f.getType())) continue;
                Field[] invFields;
                try { invFields = f.getType().getDeclaredFields(); } catch (Throwable ignored) { continue; }
                for (int i = 0; i <= invFields.length - 4; i++) {
                    if (!Modifier.isStatic(invFields[i].getModifiers()) && invFields[i].getType().isArray()
                            && !Modifier.isStatic(invFields[i + 1].getModifiers()) && invFields[i + 1].getType().isArray()
                            && isInstanceField(invFields[i + 2], int.class)
                            && !Modifier.isStatic(invFields[i + 3].getModifiers()) && invFields[i + 3].getType() == playerBase) {
                        f.setAccessible(true);
                        invFields[i].setAccessible(true);
                        invFields[i + 1].setAccessible(true);
                        invFields[i + 2].setAccessible(true);
                        playerInvField = f;
                        invMainField = invFields[i];
                        invArmorField = invFields[i + 1];
                        invSelectedField = invFields[i + 2];
                        return;
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void ensureDataWatcherFields(Object player) {
        if (dwSearched || player == null) return;
        dwSearched = true;
        Class<?> entityBase = HitJumpMod.getEntityBaseClass(player);
        Class<?> livingBase = HitJumpMod.getLivingBaseClass(player);
        Class<?> playerBase = HitJumpMod.getPlayerBaseClass(player);

        if (entityBase != null) {
            try {
                for (Field f : entityBase.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive() || isSkippableClass(f.getType())) continue;
                    Method fltM = null, strM = null;
                    boolean hasByte = false;
                    for (Method m : f.getType().getMethods()) {
                        Class<?>[] p = m.getParameterTypes();
                        if (p.length == 1 && p[0] == int.class) {
                            if (m.getReturnType() == float.class) fltM = m;
                            else if (m.getReturnType() == String.class) strM = m;
                            else if (m.getReturnType() == byte.class) hasByte = true;
                        }
                    }
                    if (fltM != null && strM != null && hasByte) {
                        f.setAccessible(true);
                        dwField = f;
                        dwGetFloatMethod = fltM;
                        dwGetStringMethod = strM;
                        break;
                    }
                }
                for (Method m : entityBase.getMethods()) {
                    if (m.getParameterTypes().length == 0 && m.getReturnType().isArray()
                            && !m.getReturnType().getComponentType().isPrimitive()
                            && m.getReturnType().getComponentType() != entityBase) {
                        entityGetInvMethod = m;
                        break;
                    }
                }
            } catch (Throwable ignored) {}
        }

        if (livingBase != null && entityGetInvMethod != null) {
            Class<?> stackCls = entityGetInvMethod.getReturnType().getComponentType();
            try {
                for (Method m : livingBase.getDeclaredMethods()) {
                    if (Modifier.isPublic(m.getModifiers()) && !Modifier.isStatic(m.getModifiers())
                            && m.getParameterTypes().length == 0 && m.getReturnType() == stackCls) {
                        entityGetHeldMethod = m;
                        break;
                    }
                }
            } catch (Throwable ignored) {}
        }

        if (playerBase != null) {
            try {
                for (Field f : playerBase.getDeclaredFields()) {
                    if (!Modifier.isStatic(f.getModifiers()) && "com.mojang.authlib.GameProfile".equals(f.getType().getName())) {
                        f.setAccessible(true);
                        profileField = f;
                        profileGetNameMethod = f.getType().getMethod("getName");
                        break;
                    }
                }
            } catch (Throwable ignored) {}
        }
    }

    private static float readEntityFloatDw(Object entity, int id) {
        if (dwField == null || dwGetFloatMethod == null) return -1.0F;
        try {
            Object dw = dwField.get(entity);
            if (dw != null) return ((Float) dwGetFloatMethod.invoke(dw, id)).floatValue();
        } catch (Throwable ignored) {}
        return -1.0F;
    }

    private static String getEntityCustomName(Object entity) {
        if (dwField == null || dwGetStringMethod == null) return null;
        try {
            Object dw = dwField.get(entity);
            if (dw != null) {
                Object val = dwGetStringMethod.invoke(dw, 2);
                return (val instanceof String) ? (String) val : null;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static String getProfileName(Object playerEnt) {
        if (profileField == null || profileGetNameMethod == null) return null;
        try {
            Object prof = profileField.get(playerEnt);
            if (prof != null) {
                Object n = profileGetNameMethod.invoke(prof);
                return (n instanceof String) ? (String) n : null;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static void ensureNbtField(Object stack) {
        if (nbtSearched || stack == null) return;
        nbtSearched = true;
        try {
            for (Field f : stack.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive() || isSkippableClass(f.getType())) continue;
                boolean hasBool = false, hasInt = false, hasShort = false;
                for (Method m : f.getType().getMethods()) {
                    Class<?>[] p = m.getParameterTypes();
                    if (p.length == 1 && p[0] == String.class) {
                        if (m.getReturnType() == boolean.class) hasBool = true;
                        else if (m.getReturnType() == int.class) hasInt = true;
                        else if (m.getReturnType() == short.class) hasShort = true;
                    }
                }
                if (hasBool && hasInt && hasShort) {
                    f.setAccessible(true);
                    stackNbtField = f;
                    return;
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void ensureScoreboardReflection(Object world) {
        if (sbSearched || world == null) return;
        sbSearched = true;
        Class<?> cls = world.getClass();
        while (cls != null && cls != Object.class && !isSkippableClass(cls)) {
            Field[] fields;
            try { fields = cls.getDeclaredFields(); } catch (Throwable ignored) { break; }
            for (Field f : fields) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive() || isSkippableClass(f.getType())) continue;
                Class<?> ft = f.getType();
                Method getSlot = null, getSorted = null, getTeam = null;
                try {
                    for (Method m : ft.getMethods()) {
                        Class<?>[] p = m.getParameterTypes();
                        Class<?> rt = m.getReturnType();
                        if (p.length == 1 && p[0] == int.class && !rt.isPrimitive() && !rt.isArray() && !isSkippableClass(rt) && rt != String.class) {
                            for (Method m2 : ft.getMethods()) {
                                Class<?>[] p2 = m2.getParameterTypes();
                                if (p2.length == 1 && p2[0] == rt && Collection.class.isAssignableFrom(m2.getReturnType())) {
                                    getSlot = m; getSorted = m2; break;
                                }
                            }
                        }
                        if (getSlot != null) break;
                    }
                    if (getSlot != null && getSorted != null) {
                        Class<?> objClass = getSlot.getReturnType();
                        for (Method om : objClass.getMethods()) {
                            if (om.getParameterTypes().length == 0 && om.getReturnType() == String.class && !"toString".equals(om.getName())) {
                                objGetDisplayNameMethod = om;
                            }
                        }
                        for (Method tm : ft.getMethods()) {
                            Class<?>[] tp = tm.getParameterTypes();
                            Class<?> trt = tm.getReturnType();
                            if (tp.length == 1 && tp[0] == String.class && !trt.isPrimitive() && !isSkippableClass(trt) && trt != objClass && trt != String.class) {
                                for (Method fm : trt.getMethods()) {
                                    Class<?>[] fp = fm.getParameterTypes();
                                    if (fp.length == 1 && fp[0] == String.class && fm.getReturnType() == String.class) {
                                        getTeam = tm; teamFormatStringMethod = fm; break;
                                    }
                                }
                                if (getTeam != null) break;
                            }
                        }
                        f.setAccessible(true);
                        worldSbField = f;
                        sbGetObjSlotMethod = getSlot;
                        sbGetSortedScoresMethod = getSorted;
                        sbGetPlayerTeamMethod = getTeam;
                        return;
                    }
                } catch (Throwable ignored) {}
            }
            cls = cls.getSuperclass();
        }
    }

    private static void bindScoreMethods(Object score) {
        if (scoreGetNameMethod != null) return;
        for (Method m : score.getClass().getMethods()) {
            if (m.getParameterTypes().length != 0) continue;
            if (m.getReturnType() == String.class && !"toString".equals(m.getName())) scoreGetNameMethod = m;
            else if (m.getReturnType() == int.class && !"hashCode".equals(m.getName())) scoreGetPointsMethod = m;
        }
    }

    private static void bindTeamFormatMethod(Object team) {
        if (teamFormatStringMethod != null) return;
        for (Method m : team.getClass().getMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 1 && p[0] == String.class && m.getReturnType() == String.class) {
                teamFormatStringMethod = m; return;
            }
        }
    }

    private static List<?> getLoadedEntities(Minecraft client) {
        try {
            List<?> best = null;
            Class<?> wc = client.world.getClass();
            while (wc != null && wc != Object.class && !isSkippableClass(wc)) {
                for (Field f : wc.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || !List.class.isAssignableFrom(f.getType())) continue;
                    f.setAccessible(true);
                    Object v = f.get(client.world);
                    if (v instanceof List) {
                        List<?> l = (List<?>) v;
                        if (l.contains(client.player) && (best == null || l.size() > best.size())) best = l;
                    }
                }
                wc = wc.getSuperclass();
            }
            return best;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isInstanceField(Field f, Class<?> t) {
        return !Modifier.isStatic(f.getModifiers()) && f.getType() == t;
    }

    private static boolean isSkippableClass(Class<?> cls) {
        if (cls == null) return true;
        String n = cls.getName();
        return n.startsWith("java.") || n.startsWith("javax.") || n.startsWith("jdk.") || n.startsWith("sun.")
                || n.startsWith("com.google.") || n.startsWith("org.apache.") || n.startsWith("io.netty.")
                || n.startsWith("it.unimi.") || n.startsWith("org.lwjgl.") || n.startsWith("org.slf4j.");
    }
}
