package com.example.hitjump;

import net.minecraft.client.Minecraft;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CoachNeglectGuard {
    public static final String CAT_SWORD = "SWORD";
    public static final String CAT_BLOCKS = "BLOCKS";
    public static final String CAT_PICKAXE = "PICKAXE";
    public static final String CAT_AXE = "AXE";
    public static final String CAT_FIREBALL = "FIREBALL";
    public static final String CAT_GAPPLE = "GAPPLE";
    public static final String CAT_TNT = "TNT";
    public static final String CAT_PEARL = "PEARL";
    public static final String CAT_UTILITY = "UTILITY";
    public static final String CAT_FLEX = "FLEX";

    public static class NeglectReport {
        public String urgentLine = "";
        public int priority = -1;
        public final List<String> details = new ArrayList<String>();
        public int misplacedActualSlot = -1;
        public int misplacedExpectedSlot = -1;
    }

    // Preferred category per hotbar slot 0..8 (1..9 in UI)
    private static final String[] SLOT_FAVORITES = {
            CAT_SWORD, CAT_BLOCKS, CAT_PICKAXE, CAT_AXE,
            CAT_FIREBALL, CAT_GAPPLE, CAT_TNT, CAT_PEARL, CAT_FLEX
    };

    // Track stack counts per hotbar slot for post-shop diffing
    private static final int[] prevHotbarCounts = new int[9];
    private static final String[] prevHotbarCats = new String[9];
    private static boolean snapshotInit = false;

    private static boolean screenOpenLastTick = false;
    private static long shopClosedAtMs = 0L;
    private static boolean pendingPostShopCheck = false;

    // Deliberate user-moved slot suppression map: category -> actualSlot
    private static final Map<String, Integer> acknowledgedSlotOverrides = new HashMap<String, Integer>();

    private static boolean invRefSearched = false;
    private static Field pInvField = null;
    private static Field pMainField = null;
    private static Field pSelSlotField = null;

    public static void snapshotCurrentHotbarAsFavorite() {
        Minecraft client = HitJumpMod.getCachedClient();
        if (client == null || client.player == null) return;
        Object[] main = getMainInventoryArray(client.player);
        if (main == null) return;
        for (int s = 0; s < 9 && s < main.length; s++) {
            String cat = classifyStack(main[s]);
            SLOT_FAVORITES[s] = cat.isEmpty() ? CAT_FLEX : cat;
        }
        acknowledgedSlotOverrides.clear();
    }

    public static void resetProfilesToDefault() {
        SLOT_FAVORITES[0] = CAT_SWORD;
        SLOT_FAVORITES[1] = CAT_BLOCKS;
        SLOT_FAVORITES[2] = CAT_PICKAXE;
        SLOT_FAVORITES[3] = CAT_AXE;
        SLOT_FAVORITES[4] = CAT_FIREBALL;
        SLOT_FAVORITES[5] = CAT_GAPPLE;
        SLOT_FAVORITES[6] = CAT_TNT;
        SLOT_FAVORITES[7] = CAT_PEARL;
        SLOT_FAVORITES[8] = CAT_FLEX;
        acknowledgedSlotOverrides.clear();
    }

    public static String getSlotFavorite(int slot0to8) {
        if (slot0to8 < 0 || slot0to8 >= 9) return CAT_FLEX;
        return SLOT_FAVORITES[slot0to8];
    }

    public static NeglectReport evaluate(Minecraft client, CoachMatchState state, HitJumpConfig c) {
        NeglectReport rep = new NeglectReport();
        if (state == null || client == null || client.player == null) {
            return rep;
        }

        long now = System.currentTimeMillis();
        Object[] main = getMainInventoryArray(client.player);
        if (main == null) {
            return rep;
        }

        String[] curCats = new String[9];
        int[] curCounts = new int[9];
        boolean hasBetterSwordInInv = false;
        int bestHotbarSwordRank = -1;
        boolean pearlInMainInv = false;
        boolean gapInMainInv = false;
        boolean fbInMainInv = false;
        boolean holdingInvisLeakItem = false;

        for (int s = 0; s < 9; s++) {
            Object st = (s < main.length) ? main[s] : null;
            String cat = classifyStack(st);
            int cnt = getCount(st);
            curCats[s] = cat;
            curCounts[s] = cnt;

            int swRank = getSwordRank(st);
            if (swRank > bestHotbarSwordRank) {
                bestHotbarSwordRank = swRank;
            }
        }

        for (int s = 9; s < main.length; s++) {
            Object st = main[s];
            if (st == null) continue;
            String cat = classifyStack(st);
            int swRank = getSwordRank(st);
            if (swRank > bestHotbarSwordRank) hasBetterSwordInInv = true;
            if (CAT_PEARL.equals(cat)) pearlInMainInv = true;
            if (CAT_GAPPLE.equals(cat)) gapInMainInv = true;
            if (CAT_FIREBALL.equals(cat)) fbInMainInv = true;
        }

        // Check active held item for Invis leak or objective mismatch
        int sel = Math.max(0, Math.min(8, state.selectedSlot));
        Object heldStack = (sel < main.length) ? main[sel] : null;
        String heldCat = classifyStack(heldStack);
        int heldSwordRank = getSwordRank(heldStack);

        if (state.inBedwarsMatch && heldStack != null && isPlayerInvisible(client.player)) {
            if (!CAT_GAPPLE.equals(heldCat) && !CAT_PEARL.equals(heldCat)) {
                holdingInvisLeakItem = true;
            }
        }

        // Detect shop GUI close -> start 600ms grace window before diffing wrong-slot purchases
        boolean screenOpen = (client.screen != null);
        if (screenOpenLastTick && !screenOpen) {
            shopClosedAtMs = now;
            pendingPostShopCheck = true;
        }
        screenOpenLastTick = screenOpen;

        if (!snapshotInit) {
            for (int s = 0; s < 9; s++) {
                prevHotbarCounts[s] = curCounts[s];
                prevHotbarCats[s] = curCats[s];
            }
            snapshotInit = true;
            return rep;
        }

        // Post-shop 600ms grace check for wrong-slot purchases
        if (pendingPostShopCheck && (now - shopClosedAtMs) >= 600L) {
            pendingPostShopCheck = false;
            for (int s = 0; s < 9; s++) {
                if (!curCats[s].isEmpty() && !CAT_FLEX.equals(curCats[s])) {
                    boolean increased = curCounts[s] > prevHotbarCounts[s] || !curCats[s].equals(prevHotbarCats[s]);
                    if (increased) {
                        int expectedSlot = findPreferredSlot(curCats[s]);
                        if (expectedSlot >= 0 && expectedSlot != s) {
                            Integer ackOverride = acknowledgedSlotOverrides.get(curCats[s]);
                            if (ackOverride == null || ackOverride.intValue() != s) {
                                rep.misplacedActualSlot = s;
                                rep.misplacedExpectedSlot = expectedSlot;
                                setUrgent(rep, FocusArrowsRenderer.PRIO_HIGH,
                                        "\u00A76\u00A7l[NEGLECT] \u00A7f" + niceName(curCats[s])
                                                + " in Slot " + (s + 1) + " (Expected " + (expectedSlot + 1) + ")");
                                rep.details.add("Shop purchase landed outside preferred slot " + (expectedSlot + 1));
                                break;
                            }
                        }
                    }
                }
            }
        }

        // Update baseline snapshot
        for (int s = 0; s < 9; s++) {
            prevHotbarCounts[s] = curCounts[s];
            prevHotbarCats[s] = curCats[s];
        }

        if (!state.inBedwarsMatch) {
            return rep;
        }

        // Rule 1: Invis Held-Item Leak (high risk of revealing position)
        if (holdingInvisLeakItem) {
            setUrgent(rep, FocusArrowsRenderer.PRIO_URGENT,
                    "\u00A7c\u00A7l[NEGLECT] \u00A7fINVIS LEAK! Switch off " + niceName(heldCat) + "!");
            rep.details.add("Holding non-clutch item while invisible exposes your silhouette");
        }

        // Rule 2: Contextual Active-Item Mismatch (only when actively engaging/bridging)
        if (rep.urgentLine.isEmpty() && c.coachNeglectIntensity >= 2) {
            if (state.inCombat && heldStack != null && (CAT_PICKAXE.equals(heldCat) || CAT_AXE.equals(heldCat))) {
                setUrgent(rep, FocusArrowsRenderer.PRIO_URGENT,
                        "\u00A7c\u00A7l[NEGLECT] \u00A7fFighting w/ " + niceName(heldCat) + " -> Swap to Sword!");
            } else if (state.totalBlocks < 12 && state.hasHomePos && state.distToHome > 18.0D) {
                setUrgent(rep, FocusArrowsRenderer.PRIO_URGENT,
                        "\u00A7c\u00A7l[NEGLECT] \u00A7fLow blocks (" + state.totalBlocks + ") -> Restock before push!");
            }
        }

        // Rule 3: Clutch / Emergency Item Trapped in Main Inventory
        if (rep.urgentLine.isEmpty() && c.coachNeglectIntensity >= 2 && (state.survivalModifier || state.hotbarFull)) {
            if (pearlInMainInv) {
                setUrgent(rep, FocusArrowsRenderer.PRIO_HIGH,
                        "\u00A76\u00A7l[NEGLECT] \u00A7fEnder Pearl in main inv -> Move to hotbar!");
                rep.details.add("Clutch Pearl is outside slots 1-9");
            } else if (gapInMainInv && state.selfHp <= 14.0F) {
                setUrgent(rep, FocusArrowsRenderer.PRIO_HIGH,
                        "\u00A76\u00A7l[NEGLECT] \u00A7fGApple in main inv -> Move to hotbar!");
            } else if (fbInMainInv && state.survivalModifier) {
                setUrgent(rep, FocusArrowsRenderer.PRIO_NORMAL,
                        "\u00A76\u00A7l[NEGLECT] \u00A7fFireball in main inv -> Move to hotbar!");
            }
        }

        // Rule 4: Wood Sword Shadowing Better Sword
        if (rep.urgentLine.isEmpty() && c.coachNeglectIntensity >= 3 && hasBetterSwordInInv && heldSwordRank == 0) {
            setUrgent(rep, FocusArrowsRenderer.PRIO_HIGH,
                    "\u00A76\u00A7l[NEGLECT] \u00A7fBetter sword in bag — don't fight w/ Wood!");
        }

        // Rule 5: 0-Bed Tool Cleanup & Full-Hotbar Stash Advice
        if (rep.urgentLine.isEmpty() && c.coachNeglectIntensity >= 3) {
            if (state.enemyBedsAliveCount == 0 && state.pickOrAxeInHotbar) {
                setUrgent(rep, FocusArrowsRenderer.PRIO_NORMAL,
                        "\u00A76\u00A7l[NEGLECT] \u00A7f0 enemy beds left -> Stash Pick/Axe");
            } else if (state.hotbarFull && state.pickOrAxeInHotbar && state.survivalModifier) {
                setUrgent(rep, FocusArrowsRenderer.PRIO_NORMAL,
                        "\u00A76\u00A7l[NEGLECT] \u00A7fHotbar full -> Stash Pick/Axe for utility");
            }
        }

        return rep;
    }

    private static int findPreferredSlot(String cat) {
        for (int s = 0; s < SLOT_FAVORITES.length; s++) {
            if (cat.equals(SLOT_FAVORITES[s])) {
                return s;
            }
        }
        return -1;
    }

    private static void setUrgent(NeglectReport rep, int prio, String line) {
        if (rep.urgentLine.isEmpty()) {
            rep.urgentLine = line;
            rep.priority = Math.max(rep.priority, prio);
        }
    }

    private static String classifyStack(Object st) {
        if (st == null) return "";
        String s = st.toString().toLowerCase();
        if (s.contains("sword")) return CAT_SWORD;
        if (s.contains("tile.cloth") || s.contains("tile.wood") || s.contains("whitestone")
                || s.contains("clay") || s.contains("obsidian")) return CAT_BLOCKS;
        if (s.contains("pickaxe")) return CAT_PICKAXE;
        if (s.contains("hatchet")) return CAT_AXE;
        if (s.contains("fireball")) return CAT_FIREBALL;
        if (s.contains("applegold")) return CAT_GAPPLE;
        if (s.contains("tile.tnt")) return CAT_TNT;
        if (s.contains("enderpearl")) return CAT_PEARL;
        if (s.contains("shears") || s.contains("bow") || s.contains("arrow") || s.contains("bucket")) return CAT_UTILITY;
        return CAT_FLEX;
    }

    private static int getSwordRank(Object st) {
        if (st == null) return -1;
        String s = st.toString().toLowerCase();
        if (!s.contains("sword")) return -1;
        if (s.contains("diamond")) return 3;
        if (s.contains("iron")) return 2;
        if (s.contains("stone")) return 1;
        return 0;
    }

    private static int getCount(Object st) {
        if (st == null) return 0;
        String s = st.toString().toLowerCase();
        int x = s.indexOf('x');
        if (x > 0 && x <= 3) {
            try { return Integer.parseInt(s.substring(0, x)); } catch (Throwable ignored) {}
        }
        return 1;
    }

    private static String niceName(String cat) {
        if (CAT_SWORD.equals(cat)) return "Sword";
        if (CAT_BLOCKS.equals(cat)) return "Blocks";
        if (CAT_PICKAXE.equals(cat)) return "Pickaxe";
        if (CAT_AXE.equals(cat)) return "Axe";
        if (CAT_FIREBALL.equals(cat)) return "Fireball";
        if (CAT_GAPPLE.equals(cat)) return "GApple";
        if (CAT_TNT.equals(cat)) return "TNT";
        if (CAT_PEARL.equals(cat)) return "Ender Pearl";
        if (CAT_UTILITY.equals(cat)) return "Utility";
        return "Item";
    }

    private static boolean isPlayerInvisible(Object player) {
        HitJumpMod.ensureEntityMotionFields(player);
        return HitJumpMod.getHurtTime(player) < 0;
    }

    private static Object[] getMainInventoryArray(Object player) {
        if (!invRefSearched && player != null) {
            invRefSearched = true;
            Class<?> pb = HitJumpMod.getPlayerBaseClass(player);
            if (pb != null) {
                try {
                    for (Field f : pb.getDeclaredFields()) {
                        if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                        Field[] ivs;
                        try { ivs = f.getType().getDeclaredFields(); } catch (Throwable ignored) { continue; }
                        for (int i = 0; i <= ivs.length - 4; i++) {
                            if (!Modifier.isStatic(ivs[i].getModifiers()) && ivs[i].getType().isArray()
                                    && !Modifier.isStatic(ivs[i + 1].getModifiers()) && ivs[i + 1].getType().isArray()
                                    && !Modifier.isStatic(ivs[i + 2].getModifiers()) && ivs[i + 2].getType() == int.class
                                    && !Modifier.isStatic(ivs[i + 3].getModifiers()) && ivs[i + 3].getType() == pb) {
                                f.setAccessible(true);
                                ivs[i].setAccessible(true);
                                ivs[i + 2].setAccessible(true);
                                pInvField = f;
                                pMainField = ivs[i];
                                pSelSlotField = ivs[i + 2];
                                break;
                            }
                        }
                        if (pInvField != null) break;
                    }
                } catch (Throwable ignored) {}
            }
        }
        if (pInvField != null && pMainField != null) {
            try {
                Object inv = pInvField.get(player);
                if (inv != null) {
                    Object arr = pMainField.get(inv);
                    if (arr instanceof Object[]) return (Object[]) arr;
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }
}
