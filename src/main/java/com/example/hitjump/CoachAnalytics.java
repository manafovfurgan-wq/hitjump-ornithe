package com.example.hitjump;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class CoachAnalytics {
    public static final int STATUS_FOLLOWED = 1;
    public static final int STATUS_MISSED = 2;
    public static final int STATUS_CONTEXT = 3;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final File HISTORY_FILE = FabricLoader.getInstance()
            .getConfigDir()
            .resolve("hitjump_coach_history.json")
            .toFile();

    public static class ChecklistEntry {
        public final String id;
        public final String summary;
        public final String kind; // "GAPPLE", "VOID_TRAP", "STASH_TOOLS", "LOOT_BANK", "LOW_BLOCKS"
        public final long issuedAtMs;
        public final long deadlineMs;
        public final int initialGapCount;
        public final int initialDiaCount;
        public final int initialEmCount;
        public final int initialBlockCount;
        public int status = 0; // 0=Pending, 1=Followed, 2=Missed, 3=Context

        public ChecklistEntry(String id, String summary, String kind, long now, long windowMs,
                              int gapCount, int diaCount, int emCount, int blockCount) {
            this.id = id;
            this.summary = summary;
            this.kind = kind;
            this.issuedAtMs = now;
            this.deadlineMs = now + windowMs;
            this.initialGapCount = gapCount;
            this.initialDiaCount = diaCount;
            this.initialEmCount = emCount;
            this.initialBlockCount = blockCount;
        }
    }

    public static class TimelineEvent {
        public final String matchClock;
        public final String tag;
        public final String text;

        public TimelineEvent(String matchClock, String tag, String text) {
            this.matchClock = matchClock;
            this.tag = tag;
            this.text = text;
        }
    }

    public static class MatchRecord {
        public long timestampMs;
        public int durationSec;
        public String result = "In Progress";
        public int kills = 0;
        public int finalKills = 0;
        public int bedsBroken = 0;
        public int deaths = 0;
        public float healthDealt = 0.0F;
        public float healthTaken = 0.0F;
        public float healthRegenerated = 0.0F;
        public int blocksUsed = 0;
        public int itemsBought = 0;
        public int diamondsLostOnDeath = 0;
        public int emeraldsLostOnDeath = 0;
        public int goldLostOnDeath = 0;
        public int checklistFollowed = 0;
        public int checklistMissed = 0;
        public int pvpRating = 75;
        public int gamesenseRating = 75;
        public int complianceRating = 100;
        public int hotbarConsistency = 100;
        public String focusGoal = "Bank diamonds & pearls before risky fights.";
    }

    public static class HistoryData {
        public List<MatchRecord> matches = new ArrayList<MatchRecord>();
        public String currentFocusGoal = "Bank diamonds & pearls before risky fights.";
        public int consecutiveQuickLosses = 0;
    }

    private static HistoryData history = new HistoryData();
    private static boolean historyLoaded = false;

    private static MatchRecord currentMatch = new MatchRecord();
    private static boolean matchTrackingActive = false;
    private static long matchStartMs = 0L;

    // Health, block & purchase deltas
    private static float lastTotalHealth = -1.0F;
    private static int lastBlockCount = -1;
    private static int lastIron = -1, lastGold = -1, lastDia = -1, lastEm = -1;
    private static int lastItemStackSignature = 0;

    // 5-second Death Autopsy state
    private static boolean wasDeadLastTick = false;
    private static String deathAutopsyLine = "";
    private static long deathAutopsyUntilMs = 0L;
    private static int preDeathDia = 0, preDeathEm = 0, preDeathGold = 0, preDeathBlocks = 0, preDeathGaps = 0;

    private static final List<ChecklistEntry> activeChecklist = new ArrayList<ChecklistEntry>();
    private static final List<TimelineEvent> timeline = new ArrayList<TimelineEvent>();
    private static long lastChecklistIssuedMs = 0L;

    public static void ensureLoaded() {
        if (historyLoaded) return;
        historyLoaded = true;
        if (!HISTORY_FILE.exists()) return;
        try (Reader reader = new InputStreamReader(new FileInputStream(HISTORY_FILE), StandardCharsets.UTF_8)) {
            HistoryData loaded = GSON.fromJson(reader, HistoryData.class);
            if (loaded != null) {
                if (loaded.matches == null) loaded.matches = new ArrayList<MatchRecord>();
                if (loaded.currentFocusGoal == null || loaded.currentFocusGoal.isEmpty()) {
                    loaded.currentFocusGoal = "Bank diamonds & pearls before risky fights.";
                }
                history = loaded;
            }
        } catch (Throwable ignored) {
        }
    }

    public static void saveHistory() {
        ensureLoaded();
        if (history.matches.size() > 50) {
            while (history.matches.size() > 50) {
                history.matches.remove(0);
            }
        }
        File parent = HISTORY_FILE.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        try (Writer writer = new OutputStreamWriter(new FileOutputStream(HISTORY_FILE), StandardCharsets.UTF_8)) {
            GSON.toJson(history, writer);
        } catch (Throwable ignored) {
        }
    }

    public static void clearHistory() {
        history.matches.clear();
        history.consecutiveQuickLosses = 0;
        history.currentFocusGoal = "Bank diamonds & pearls before risky fights.";
        saveHistory();
    }

    public static HistoryData getHistory() {
        ensureLoaded();
        return history;
    }

    public static MatchRecord getCurrentMatch() {
        return currentMatch;
    }

    public static List<ChecklistEntry> getChecklist() {
        return activeChecklist;
    }

    public static List<TimelineEvent> getTimeline() {
        return timeline;
    }

    public static String getActiveDeathAutopsy(long now) {
        if (!HitJumpConfig.getInstance().coachDeathAutopsy) return "";
        if (deathAutopsyLine == null || deathAutopsyLine.isEmpty()) return "";
        if (now > deathAutopsyUntilMs) {
            deathAutopsyLine = "";
            return "";
        }
        return deathAutopsyLine;
    }

    public static void startMatchIfNeeded(long now) {
        ensureLoaded();
        if (!matchTrackingActive) {
            matchTrackingActive = true;
            matchStartMs = now;
            currentMatch = new MatchRecord();
            currentMatch.timestampMs = now;
            currentMatch.focusGoal = history.currentFocusGoal;
            activeChecklist.clear();
            timeline.clear();
            lastTotalHealth = -1.0F;
            lastBlockCount = -1;
            lastIron = -1;
            recordTimeline(now, "START", "Match started — Focus: " + history.currentFocusGoal);
        }
    }

    public static void recordKill(boolean isFinal, String victim) {
        long now = System.currentTimeMillis();
        startMatchIfNeeded(now);
        if (isFinal) {
            currentMatch.finalKills++;
            recordTimeline(now, "FINAL", "Final kill on " + victim);
        } else {
            currentMatch.kills++;
            recordTimeline(now, "KILL", "Eliminated " + victim);
        }
    }

    public static void recordBedBroken(String team) {
        long now = System.currentTimeMillis();
        startMatchIfNeeded(now);
        currentMatch.bedsBroken++;
        recordTimeline(now, "BED", "Destroyed " + (team.isEmpty() ? "enemy" : team) + " bed");
    }

    public static void recordHealthDamageDealt(float approxHp) {
        if (approxHp > 0.0F && approxHp <= 40.0F) {
            currentMatch.healthDealt += approxHp;
        }
    }

    public static void registerSuggestion(String kind, String summary, CoachMatchState state, long now, long windowMs) {
        if (!matchTrackingActive || state == null || summary == null || summary.isEmpty()) return;
        if (now - lastChecklistIssuedMs < 3500L) return;

        for (int i = 0; i < activeChecklist.size(); i++) {
            ChecklistEntry existing = activeChecklist.get(i);
            if (existing.status == 0 && existing.kind.equals(kind) && (now - existing.issuedAtMs) < 12000L) {
                return;
            }
        }

        lastChecklistIssuedMs = now;
        String id = kind + "_" + now;
        activeChecklist.add(new ChecklistEntry(
                id, summary, kind, now, windowMs,
                state.gappleCount, state.diamonds, state.emeralds, state.totalBlocks
        ));
        if (activeChecklist.size() > 32) {
            activeChecklist.remove(0);
        }
    }

    public static void tick(Minecraft client, CoachMatchState state, HitJumpConfig c) {
        if (client == null || client.player == null || state == null) return;
        ensureLoaded();
        long now = System.currentTimeMillis();

        if (state.inBedwarsMatch) {
            startMatchIfNeeded(now);
        }

        // Track self health taken & regenerated
        float curHealth = Math.max(0.0F, state.selfHp + state.selfAbsorption);
        boolean isDeadNow = (state.selfHp <= 0.05F);

        if (isDeadNow && !wasDeadLastTick && matchTrackingActive) {
            currentMatch.deaths++;
            currentMatch.diamondsLostOnDeath += preDeathDia;
            currentMatch.emeraldsLostOnDeath += preDeathEm;
            currentMatch.goldLostOnDeath += preDeathGold;
            buildDeathAutopsy(state, now);
            recordTimeline(now, "DEATH", CoachSensors.stripFormatting(deathAutopsyLine));
        } else if (!isDeadNow && wasDeadLastTick) {
            // Freshly respawned — reset baseline health so respawn heal doesn't count as regen
            lastTotalHealth = curHealth;
        } else if (!isDeadNow && lastTotalHealth >= 0.0F && matchTrackingActive) {
            float diff = curHealth - lastTotalHealth;
            if (diff < -0.15F) {
                currentMatch.healthTaken += Math.abs(diff);
            } else if (diff > 0.15F) {
                currentMatch.healthRegenerated += diff;
            }
        }
        wasDeadLastTick = isDeadNow;
        if (!isDeadNow) {
            lastTotalHealth = curHealth;
            preDeathDia = state.diamonds;
            preDeathEm = state.emeralds;
            preDeathGold = state.gold;
            preDeathBlocks = state.totalBlocks;
            preDeathGaps = state.gappleCount;
        }

        // Track blocks used & items bought
        if (matchTrackingActive) {
            if (lastBlockCount >= 0 && state.totalBlocks < lastBlockCount && !isDeadNow) {
                int spentBlocks = lastBlockCount - state.totalBlocks;
                if (spentBlocks <= 64 && state.diamonds == lastDia && state.emeralds == lastEm) {
                    currentMatch.blocksUsed += spentBlocks;
                }
            }
            lastBlockCount = state.totalBlocks;

            int stackSig = state.selectedSlot * 1000 + state.gappleCount * 73 + state.fireballCount * 59
                    + state.pearlCount * 41 + state.tntCount * 37 + (state.hasPickaxe ? 11 : 0)
                    + (state.hasAxe ? 13 : 0) + (state.hasShears ? 17 : 0) + state.selfArmorTier * 29;
            boolean guiOpen = (client.screen != null);
            if (lastIron >= 0 && stackSig != lastItemStackSignature && !isDeadNow) {
                boolean currencyDropped = (state.iron < lastIron) || (state.gold < lastGold)
                        || (state.diamonds < lastDia) || (state.emeralds < lastEm);
                if (currencyDropped || (guiOpen && stackSig > lastItemStackSignature)) {
                    currentMatch.itemsBought++;
                }
            }
            lastIron = state.iron;
            lastGold = state.gold;
            lastDia = state.diamonds;
            lastEm = state.emeralds;
            lastItemStackSignature = stackSig;
        }

        // Evaluate pending Coach Checklist items
        evaluateChecklist(state, now);
    }

    private static void buildDeathAutopsy(CoachMatchState state, long now) {
        if (!HitJumpConfig.getInstance().coachDeathAutopsy) return;
        deathAutopsyUntilMs = now + 5200L;
        if (preDeathDia >= 3 || preDeathEm >= 2) {
            deathAutopsyLine = "\u00A7c[AUTOPSY] \u00A7fDied w/ " + preDeathDia + "d " + preDeathEm + "e — E-Chest before fighting!";
        } else if (preDeathGaps > 0 && state.selfAbsorption <= 0.1F) {
            deathAutopsyLine = "\u00A7e[AUTOPSY] \u00A7fDied w/ " + preDeathGaps + " GApple unused — pre-gap bad matchups!";
        } else if (preDeathBlocks <= 2 && state.distToHome > 16.0D) {
            deathAutopsyLine = "\u00A7c[AUTOPSY] \u00A7fDied w/ " + preDeathBlocks + " blocks — restock blocks before pushing!";
        } else if (state.nearestEnemy != null && state.nearestEnemy.armorTier > state.selfArmorTier) {
            deathAutopsyLine = "\u00A7e[AUTOPSY] \u00A7fOut-armored on death — grab upgrades/gear first.";
        } else {
            deathAutopsyLine = "\u00A7b[AUTOPSY] \u00A7fTrade logged — check if fight was worth tempo.";
        }
    }

    private static void evaluateChecklist(CoachMatchState state, long now) {
        for (int i = 0; i < activeChecklist.size(); i++) {
            ChecklistEntry entry = activeChecklist.get(i);
            if (entry.status != 0) continue;

            boolean succeeded = false;
            if ("GAPPLE".equals(entry.kind)) {
                succeeded = (state.gappleCount < entry.initialGapCount) || (state.selfAbsorption > 0.2F);
            } else if ("VOID_TRAP".equals(entry.kind)) {
                succeeded = (state.distToHome < 14.0D) || (state.selfHp <= 0.05F);
            } else if ("STASH_TOOLS".equals(entry.kind)) {
                succeeded = !state.pickOrAxeInHotbar;
            } else if ("LOOT_BANK".equals(entry.kind)) {
                succeeded = (state.diamonds < entry.initialDiaCount) || (state.emeralds < entry.initialEmCount)
                        || (state.distToHome < 12.0D);
            } else if ("LOW_BLOCKS".equals(entry.kind)) {
                succeeded = state.totalBlocks >= 24;
            }

            if (succeeded) {
                entry.status = STATUS_FOLLOWED;
                currentMatch.checklistFollowed++;
                recordTimeline(now, "CHECK \u2713", "Followed: " + entry.summary);
            } else if (now >= entry.deadlineMs) {
                entry.status = STATUS_MISSED;
                currentMatch.checklistMissed++;
                recordTimeline(now, "CHECK \u2717", "Missed: " + entry.summary);
            }
        }
    }

    public static void finalizeMatch(boolean won, HitJumpConfig c) {
        if (!matchTrackingActive) return;
        matchTrackingActive = false;
        long now = System.currentTimeMillis();
        currentMatch.durationSec = (int) Math.max(1L, (now - matchStartMs) / 1000L);
        currentMatch.result = won ? "Victory" : "Defeat";

        // Finalize any still-pending checklist items as Missed
        for (int i = 0; i < activeChecklist.size(); i++) {
            ChecklistEntry e = activeChecklist.get(i);
            if (e.status == 0) {
                e.status = STATUS_MISSED;
                currentMatch.checklistMissed++;
            }
        }

        // Compute Compliance Rating (0-100)
        int totalDecided = currentMatch.checklistFollowed + currentMatch.checklistMissed;
        int comp = (totalDecided > 0)
                ? Math.round((currentMatch.checklistFollowed * 100.0F) / totalDecided)
                : 100;
        currentMatch.complianceRating = clamp100(comp);

        // Compute PvP Rating (0-100)
        float ratio = currentMatch.healthDealt / Math.max(10.0F, currentMatch.healthTaken);
        int pvp = 62
                + Math.min(18, currentMatch.kills * 4 + currentMatch.finalKills * 6)
                + Math.min(14, Math.round((ratio - 0.8F) * 12.0F))
                - Math.min(16, currentMatch.deaths * 3);
        currentMatch.pvpRating = clamp100(pvp);

        // Compute Gamesense Rating (0-100)
        int leakPenalty = Math.min(24, currentMatch.diamondsLostOnDeath * 4
                + currentMatch.emeraldsLostOnDeath * 5 + (currentMatch.goldLostOnDeath / 12) * 3);
        int gs = 55
                + Math.round(currentMatch.complianceRating * 0.25F)
                + Math.min(16, currentMatch.bedsBroken * 8 + currentMatch.finalKills * 3)
                - leakPenalty;
        currentMatch.gamesenseRating = clamp100(gs);

        currentMatch.hotbarConsistency = clamp100(100 - currentMatch.checklistMissed * 8);

        // Pick #1 Next-Match Focus Goal
        if (currentMatch.diamondsLostOnDeath + currentMatch.emeraldsLostOnDeath >= 3) {
            currentMatch.focusGoal = "Bank Diamonds/Emeralds in E-Chest before risky fights.";
        } else if (currentMatch.checklistMissed > currentMatch.checklistFollowed && totalDecided >= 2) {
            currentMatch.focusGoal = "Act faster on Coach calls (pre-gap, traps & DC windows).";
        } else if (currentMatch.bedsBroken == 0 && currentMatch.durationSec > 150) {
            currentMatch.focusGoal = "Exploit defender deaths/DCs early to secure bed breaks.";
        } else {
            currentMatch.focusGoal = "Keep hotbar clean & preserve life when bed is threatened.";
        }

        history.currentFocusGoal = currentMatch.focusGoal;
        if (!won && currentMatch.durationSec < 180) {
            history.consecutiveQuickLosses++;
        } else {
            history.consecutiveQuickLosses = 0;
        }
        history.matches.add(currentMatch);
        saveHistory();

        if (c.coachPostReviewMode > 0) {
            printPostGameChatReport(c.coachPostReviewMode);
        }
    }

    private static void printPostGameChatReport(int mode) {
        Minecraft mc = HitJumpMod.getCachedClient();
        if (mc == null || mc.player == null) return;
        String header = "\u00A76\u00A7l[Coach Review] \u00A7f" + currentMatch.result
                + " \u00A77(" + formatDuration(currentMatch.durationSec) + ") | "
                + "\u00A7bPvP: " + currentMatch.pvpRating + " \u00A77| "
                + "\u00A7aSense: " + currentMatch.gamesenseRating + " \u00A77| "
                + "\u00A7eComp: " + currentMatch.complianceRating + "%";
        sendLocalChat(mc.player, header);

        if (mode >= 2) {
            sendLocalChat(mc.player, "\u00A77Stats: \u00A7fK:" + currentMatch.kills
                    + " FK:" + currentMatch.finalKills
                    + " Beds:" + currentMatch.bedsBroken
                    + " | HP D/T/R: " + Math.round(currentMatch.healthDealt)
                    + "/" + Math.round(currentMatch.healthTaken)
                    + "/" + Math.round(currentMatch.healthRegenerated)
                    + " | Blk:" + currentMatch.blocksUsed
                    + " Buy:" + currentMatch.itemsBought);
        }
        if (mode >= 3) {
            sendLocalChat(mc.player, "\u00A7eNext Focus: \u00A7f" + currentMatch.focusGoal);
        }
    }

    private static void sendLocalChat(Object player, String msg) {
        if (player == null || msg == null) return;
        try {
            for (java.lang.reflect.Method m : player.getClass().getMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 1 && !p[0].isPrimitive() && !p[0].getName().startsWith("java.")) {
                    for (java.lang.reflect.Constructor<?> ctor : p[0].getConstructors()) {
                        Class<?>[] cp = ctor.getParameterTypes();
                        if (cp.length == 1 && cp[0] == String.class) {
                            Object chatComp = ctor.newInstance(msg);
                            m.invoke(player, chatComp);
                            return;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void recordTimeline(long now, String tag, String text) {
        long sec = Math.max(0L, (now - matchStartMs) / 1000L);
        String clock = (sec / 60L) + ":" + ((sec % 60L) < 10L ? "0" : "") + (sec % 60L);
        timeline.add(0, new TimelineEvent(clock, tag, text));
        if (timeline.size() > 40) {
            timeline.remove(timeline.size() - 1);
        }
    }

    private static String formatDuration(int totalSec) {
        int m = totalSec / 60;
        int s = totalSec % 60;
        return m + "m" + (s < 10 ? "0" : "") + s + "s";
    }

    private static int clamp100(int v) {
        return v < 0 ? 0 : (v > 100 ? 100 : v);
    }
}
