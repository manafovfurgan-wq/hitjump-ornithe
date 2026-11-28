package com.example.hitjump;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CoachMatchState {
    public static final int PHASE_OPENING = 0;
    public static final int PHASE_MIDGAME = 1;
    public static final int PHASE_ENDGAME = 2;

    public static final int QUEUE_1S_2S = 1;
    public static final int QUEUE_3S_4S = 2;
    public static final int QUEUE_4V4 = 3;

    public static final int ENEMY_ALIVE = 0;
    public static final int ENEMY_RESPAWNING = 1;
    public static final int ENEMY_DISCONNECTED = 2;
    public static final int ENEMY_ELIMINATED = 3;

    public static final String[] TEAM_KEYS = {
            "Red", "Blue", "Green", "Yellow", "Aqua", "White", "Pink", "Gray"
    };

    public static final String[] TEAM_COLORS = {
            "\u00A7c", "\u00A79", "\u00A7a", "\u00A7e", "\u00A7b", "\u00A7f", "\u00A7d", "\u00A77"
    };

    public static class TeamInfo {
        public final String name;
        public final String colorCode;
        public boolean present = false;
        public boolean isOwnTeam = false;
        public boolean bedAlive = true;
        public int aliveCount = 0;
        public boolean eliminated = false;
        public long eliminatedAtMs = 0L;

        public int recentKills = 0;
        public int finalKills = 0;
        public int bedsBroken = 0;
        public int basePressures = 0;
        public long lastKillMs = 0L;
        public long lastBedBreakMs = 0L;
        public long lastFightMs = 0L;
        public String lastFoughtTeam = null;

        public int threatScore = 0;
        public boolean spottedDiaGear = false;
        public boolean hasHealPool = false;
        public String knownDefense = "";

        public double lastSeenX = 0.0D;
        public double lastSeenY = 0.0D;
        public double lastSeenZ = 0.0D;
        public long lastSeenMs = 0L;
        public String lastSeenDir = "";

        public TeamInfo(String name, String colorCode) {
            this.name = name;
            this.colorCode = colorCode;
        }

        public String formattedName() {
            return colorCode + name + "\u00A7f";
        }
    }

    public static class EnemyProfile {
        public final String name;
        public String team = "";
        public int state = ENEMY_ALIVE;
        public long respawnUntilMs = 0L;
        public long stateChangedMs = 0L;

        public boolean visibleNow = false;
        public double lastX = 0.0D;
        public double lastY = 0.0D;
        public double lastZ = 0.0D;
        public double lastDist = 999.0D;
        public long lastSeenMs = 0L;

        public float lastHp = 20.0F;
        public int armorTier = 0; // 0=Leather, 1=Chain, 2=Iron, 3=Diamond
        public int totalProt = 0;
        public boolean hasFeatherFalling = false;
        public int sharpLevel = 0;
        public int swordTier = 0; // 0=Wood, 1=Stone, 2=Iron, 3=Diamond
        public boolean holdingFireball = false;
        public boolean holdingBow = false;
        public boolean holdingPearl = false;
        public boolean holdingKbStick = false;

        public int engagementsWithSelf = 0;
        public int timesSeenAtMid = 0;
        public String behaviorTag = "";

        public EnemyProfile(String name) {
            this.name = name;
        }
    }

    public static class GeneratorNode {
        public final boolean isEmerald;
        public double x, y, z;
        public String dirLabel = "";
        public long lastSyncedMs = 0L;
        public long nextSpawnMs = 0L;
        public long lastVisitedMs = 0L;
        public String nearestTeam = "";

        public GeneratorNode(boolean isEmerald, double x, double y, double z) {
            this.isEmerald = isEmerald;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    public static class OpportunityWindow {
        public final String id;
        public final String type;
        public final String team;
        public final String player;
        public final String headline;
        public final String detail;
        public final int priority; // 0=Low, 1=Normal, 2=High, 3=Urgent
        public final int targetWidget;
        public final long createdMs;
        public final long expiresMs;
        public final boolean confirmed;

        public OpportunityWindow(String id, String type, String team, String player,
                                 String headline, String detail, int priority,
                                 int targetWidget, long now, long ttlMs, boolean confirmed) {
            this.id = id;
            this.type = type;
            this.team = team;
            this.player = player;
            this.headline = headline;
            this.detail = detail;
            this.priority = priority;
            this.targetWidget = targetWidget;
            this.createdMs = now;
            this.expiresMs = now + ttlMs;
            this.confirmed = confirmed;
        }
    }

    // Match Lifecycle & Classification
    public boolean inBedwarsMatch = false;
    public long matchStartMs = 0L;
    public int detectedQueue = QUEUE_1S_2S;
    public int matchPhase = PHASE_OPENING;
    public boolean survivalModifier = false;
    public String momentumState = "Quiet";
    public String mapName = "";
    public String rushArchetype = "Side Rush (32-48 Wool)";
    public int recommendedStartBlocks = 48;

    // Scoreboard Event & Generator Timers
    public String nextEventName = "";
    public int nextEventSeconds = -1;
    public int diamondTier = 1;
    public int emeraldTier = 1;
    public long nextDiamondDropMs = 0L;
    public long nextEmeraldDropMs = 0L;
    public int enemyBedsAliveCount = 0;
    public int aliveTeamsCount = 0;
    public int recentBedsBroken30s = 0;
    public int recentFinals30s = 0;

    // Teams, Enemies, Generators, Opportunities
    public final Map<String, TeamInfo> teams = new HashMap<String, TeamInfo>();
    public final Map<String, EnemyProfile> enemies = new HashMap<String, EnemyProfile>();
    public final List<GeneratorNode> generators = new ArrayList<GeneratorNode>();
    public final List<OpportunityWindow> opportunities = new ArrayList<OpportunityWindow>();
    public final List<Long> recentBedBreakTimes = new ArrayList<Long>();
    public final List<Long> recentFinalKillTimes = new ArrayList<Long>();

    // Local Player State
    public String ownTeam = "";
    public boolean ownBedAlive = true;
    public boolean hasHomePos = false;
    public double homeX = 0.0D, homeY = 0.0D, homeZ = 0.0D;
    public double selfX = 0.0D, selfY = 0.0D, selfZ = 0.0D;
    public double distToHome = 0.0D;

    public float selfHp = 20.0F;
    public float selfAbsorption = 0.0F;
    public boolean inCombat = false;
    public long lastCombatMs = 0L;
    public long lastSelfActionSoundMs = 0L;

    public String lastCombatTargetName = "";
    public String lastCombatTargetTeam = "";
    public long lastCombatTargetMs = 0L;
    public String lastKilledPlayerName = "";
    public String lastKilledPlayerTeam = "";
    public long lastKilledPlayerMs = 0L;

    // Team Upgrades & Trap Tracking
    public int activeTrapCount = 0;
    public long lastTrapTriggeredMs = 0L;
    public boolean teamHasSharpness = false;
    public int teamProtLevel = 0;
    public boolean teamHasHealPool = false;

    // Teammate Coordination State
    public int visibleTeammatesNearHome = 0;
    public int visibleTeammatesAtDia = 0;
    public int visibleTeammatesAtMid = 0;
    public long teammateRespawnUntilMs = 0L;

    // Inventory & Ender Chest Snapshot
    public int iron = 0;
    public int gold = 0;
    public int diamonds = 0;
    public int emeralds = 0;
    public int woolCount = 0;
    public int totalBlocks = 0;
    public int gappleCount = 0;
    public boolean gappleInHotbar = false;
    public int fireballCount = 0;
    public int pearlCount = 0;
    public int tntCount = 0;
    public boolean hasPickaxe = false;
    public boolean hasAxe = false;
    public boolean hasShears = false;
    public boolean pickOrAxeInHotbar = false;
    public boolean hotbarFull = false;
    public int selectedSlot = 0;

    public int selfArmorTier = 0;
    public int selfTotalProt = 0;
    public boolean selfHasFeatherFalling = false;
    public int selfSwordTier = 0;
    public int selfSharpLevel = 0;

    public int ecIron = 0;
    public int ecGold = 0;
    public int ecDiamonds = 0;
    public int ecEmeralds = 0;

    // Nearest Visible Threats
    public EnemyProfile nearestEnemy = null;
    public int visibleEnemiesWithin16m = 0;
    public String topThreatTeam = "";

    // Rendered HUD Outputs (read directly by HudSuiteRenderer)
    public String hudTimerStrip = "";
    public final List<String> hudMicroLines = new ArrayList<String>();
    public final List<String> hudMacroLines = new ArrayList<String>();
    public String hudNeglectLine = "";
    public final List<String> hudExplainLines = new ArrayList<String>();

    public CoachMatchState() {
        initTeams();
    }

    public void resetMatch() {
        long now = System.currentTimeMillis();
        inBedwarsMatch = false;
        matchStartMs = now;
        matchPhase = PHASE_OPENING;
        survivalModifier = false;
        momentumState = "Quiet";
        nextEventName = "";
        nextEventSeconds = -1;
        diamondTier = 1;
        emeraldTier = 1;
        nextDiamondDropMs = now + 30000L;
        nextEmeraldDropMs = now + 65000L;
        enemyBedsAliveCount = 0;
        aliveTeamsCount = 0;
        recentBedsBroken30s = 0;
        recentFinals30s = 0;

        teams.clear();
        initTeams();
        enemies.clear();
        generators.clear();
        opportunities.clear();
        recentBedBreakTimes.clear();
        recentFinalKillTimes.clear();

        ownTeam = "";
        ownBedAlive = true;
        hasHomePos = false;
        distToHome = 0.0D;
        inCombat = false;
        lastCombatMs = 0L;
        lastCombatTargetName = "";
        lastCombatTargetTeam = "";
        lastCombatTargetMs = 0L;
        lastKilledPlayerName = "";
        lastKilledPlayerTeam = "";
        lastKilledPlayerMs = 0L;

        activeTrapCount = 0;
        lastTrapTriggeredMs = 0L;
        teamHasSharpness = false;
        teamProtLevel = 0;
        teamHasHealPool = false;

        visibleTeammatesNearHome = 0;
        visibleTeammatesAtDia = 0;
        visibleTeammatesAtMid = 0;
        teammateRespawnUntilMs = 0L;

        ecIron = 0; ecGold = 0; ecDiamonds = 0; ecEmeralds = 0;
        nearestEnemy = null;
        visibleEnemiesWithin16m = 0;
        topThreatTeam = "";

        hudTimerStrip = "";
        hudMicroLines.clear();
        hudMacroLines.clear();
        hudNeglectLine = "";
        hudExplainLines.clear();
    }

    private void initTeams() {
        for (int i = 0; i < TEAM_KEYS.length; i++) {
            teams.put(TEAM_KEYS[i], new TeamInfo(TEAM_KEYS[i], TEAM_COLORS[i]));
        }
    }

    public TeamInfo getTeam(String key) {
        if (key == null || key.isEmpty()) return null;
        return teams.get(key);
    }

    public EnemyProfile getOrCreateEnemy(String name, String team) {
        if (name == null || name.isEmpty()) return null;
        EnemyProfile ep = enemies.get(name.toLowerCase());
        if (ep == null) {
            ep = new EnemyProfile(name);
            enemies.put(name.toLowerCase(), ep);
        }
        if (team != null && !team.isEmpty()) {
            ep.team = team;
        }
        return ep;
    }

    public void addOpportunity(OpportunityWindow win) {
        if (win == null) return;
        for (int i = opportunities.size() - 1; i >= 0; i--) {
            if (opportunities.get(i).id.equals(win.id)) {
                opportunities.remove(i);
            }
        }
        opportunities.add(win);
    }

    public void removeOpportunityByPrefix(String prefix) {
        for (int i = opportunities.size() - 1; i >= 0; i--) {
            if (opportunities.get(i).id.startsWith(prefix)) {
                opportunities.remove(i);
            }
        }
    }

    public int getEffectiveQueue(HitJumpConfig config) {
        if (config.coachQueueMode == 1) return QUEUE_1S_2S;
        if (config.coachQueueMode == 2) return QUEUE_3S_4S;
        if (config.coachQueueMode == 3) return QUEUE_4V4;
        return detectedQueue;
    }

    public int getDiamondIntervalSec() {
        if (diamondTier >= 3) return 12;
        if (diamondTier == 2) return 23;
        return 30;
    }

    public int getEmeraldIntervalSec() {
        if (emeraldTier >= 3) return 35;
        if (emeraldTier == 2) return 50;
        return 65;
    }

    public int totalDiamonds() {
        return diamonds + ecDiamonds;
    }

    public int totalEmeralds() {
        return emeralds + ecEmeralds;
    }

    public int totalGold() {
        return gold + ecGold;
    }

    public String phaseTag() {
        String base = (matchPhase == PHASE_OPENING) ? "OPEN"
                : (matchPhase == PHASE_ENDGAME ? "END" : "MID");
        return survivalModifier ? (base + "+CLUTCH") : base;
    }

    public static String normalizeTeamName(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String lower = raw.toLowerCase();
        for (int i = 0; i < TEAM_KEYS.length; i++) {
            if (lower.contains(TEAM_KEYS[i].toLowerCase())) {
                return TEAM_KEYS[i];
            }
        }
        if (lower.contains("grey")) return "Gray";
        return "";
    }

    public static String teamFromColorCode(char code) {
        switch (Character.toLowerCase(code)) {
            case 'c': case '4': return "Red";
            case '9': case '1': return "Blue";
            case 'a': case '2': return "Green";
            case 'e': case '6': return "Yellow";
            case 'b': case '3': return "Aqua";
            case 'f': return "White";
            case 'd': case '5': return "Pink";
            case '7': case '8': return "Gray";
            default: return "";
        }
    }
}
