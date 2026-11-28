package com.example.hitjump;

public class CoachPhaseEconomy {
    public static class EconomyAdvice {
        public String buyNow = "";
        public String saveFor = "";
        public String skipWarning = "";
        public String phaseBlunder = "";
        public boolean urgentSpend = false;
        public boolean hasRecommendation = false;
    }

    public static EconomyAdvice evaluate(CoachMatchState state, HitJumpConfig c) {
        EconomyAdvice adv = new EconomyAdvice();
        if (state == null || !state.inBedwarsMatch) {
            return adv;
        }

        int queue = state.getEffectiveQueue(c);
        int totDia = state.totalDiamonds();
        int totEm = state.totalEmeralds();
        int totGold = state.totalGold();

        int sharpCost = (queue == CoachMatchState.QUEUE_1S_2S) ? 4 : 8;
        int protCost = nextProtCost(queue, state.teamProtLevel);
        int trapCost = nextTrapCost(state.activeTrapCount);
        String ecDiaNote = (state.ecDiamonds > 0 && state.diamonds < sharpCost) ? " (incl. E-Chest)" : "";
        String ecEmNote = (state.ecEmeralds > 0 && state.emeralds < 4) ? " (incl. E-Chest)" : "";

        // 1. Phase Blunder Detection
        if (state.matchPhase == CoachMatchState.PHASE_ENDGAME && totEm >= 4) {
            adv.phaseBlunder = "Stop hoarding " + totEm + " Em in Endgame -> Convert to Pearl/Armor!";
            adv.urgentSpend = true;
        } else if (state.matchPhase == CoachMatchState.PHASE_OPENING && state.gold >= 12 && state.totalBlocks < 16) {
            adv.phaseBlunder = "Opening: Buy Wool first — don't camp gen for Iron Armor!";
        } else if (state.survivalModifier && state.ownBedAlive == false && state.diamonds >= 1 && state.activeTrapCount == 0) {
            adv.skipWarning = "SKIP Traps (bed gone) -> Save Dia for Prot/Sharp";
        }

        // 2. SURVIVAL MODIFIER / ENDGAME PRIORITIES (Life & Mobility First)
        if (state.survivalModifier || state.matchPhase == CoachMatchState.PHASE_ENDGAME) {
            if (totEm >= 4 && state.pearlCount == 0) {
                adv.buyNow = "BUY NOW: Ender Pearl (4 Em)" + ecEmNote;
                adv.urgentSpend = true;
            } else if (totEm >= 6 && state.selfArmorTier < 3) {
                adv.buyNow = "BUY NOW: Diamond Armor (6 Em)" + ecEmNote;
                adv.urgentSpend = true;
            } else if (totGold >= 3 && state.gappleCount == 0) {
                adv.buyNow = "BUY NOW: Golden Apple (3g)";
            } else if (state.iron >= 40 && state.fireballCount == 0) {
                adv.buyNow = "BUY NOW: Fireball (40i) for clutch/knock";
            } else if (!state.teamHasSharpness && totDia >= sharpCost) {
                adv.buyNow = "BUY NOW: Sharpness (" + sharpCost + " Dia)" + ecDiaNote;
            } else if (protCost > 0 && totDia >= protCost) {
                adv.buyNow = "BUY NOW: Prot " + roman(state.teamProtLevel + 1) + " (" + protCost + " Dia)" + ecDiaNote;
            } else if (totEm >= 2 && totEm < 4 && state.pearlCount == 0) {
                adv.saveFor = "SAVE FOR: Pearl (" + (4 - totEm) + " more Em)";
            }

            if (state.enemyBedsAliveCount == 0 && (state.hasPickaxe || state.hasAxe)) {
                adv.skipWarning = "SKIP Tool upgrades (0 enemy beds left)";
            }
        }
        // 3. OPENING PHASE PRIORITIES (Fast Rush Economy)
        else if (state.matchPhase == CoachMatchState.PHASE_OPENING) {
            if (state.totalBlocks < state.recommendedStartBlocks && state.iron >= 4) {
                int need = state.recommendedStartBlocks - state.totalBlocks;
                adv.buyNow = "BUY NOW: Wool (" + need + " more blocks for 1st rush)";
            } else if (state.ownBedAlive && state.activeTrapCount == 0 && totDia >= trapCost) {
                adv.buyNow = "BUY NOW: Miner Fatigue Trap (1 Dia)";
            } else if (!state.teamHasSharpness && totDia >= sharpCost) {
                adv.buyNow = "BUY NOW: Sharpness (" + sharpCost + " Dia)";
            } else if (protCost > 0 && totDia >= protCost) {
                adv.buyNow = "BUY NOW: Prot I (" + protCost + " Dia)";
            } else if (state.gold >= 3 && state.gappleCount == 0 && c.coachPlaystyle == 0) {
                adv.buyNow = "BUY NOW: Golden Apple (3g) for safe opening";
            } else if (totDia > 0 && totDia < sharpCost && !state.teamHasSharpness) {
                adv.saveFor = "SAVE FOR: Sharpness (" + (sharpCost - totDia) + " more Dia)";
            }
        }
        // 4. MIDGAME PHASE PRIORITIES (Permanent Upgrades + Mid Control)
        else {
            if (state.ownBedAlive && state.activeTrapCount == 0 && totDia >= trapCost) {
                adv.buyNow = "BUY NOW: Miner Fatigue Trap (" + trapCost + " Dia)";
                adv.urgentSpend = true;
            } else if (!state.teamHasSharpness && totDia >= sharpCost) {
                adv.buyNow = "BUY NOW: Sharpness (" + sharpCost + " Dia)" + ecDiaNote;
                adv.urgentSpend = true;
            } else if (protCost > 0 && totDia >= protCost) {
                adv.buyNow = "BUY NOW: Prot " + roman(state.teamProtLevel + 1) + " (" + protCost + " Dia)" + ecDiaNote;
            } else if (totEm >= 4 && c.coachPlaystyle == 2) {
                adv.buyNow = "BUY NOW: Pearl/Pots (4 Em) — keep pressure!" + ecEmNote;
                adv.urgentSpend = true;
            } else if (totEm >= 4) {
                adv.buyNow = "BUY NOW: Pearl + Invis OR Obsidian (4 Em)" + ecEmNote;
            } else if (totGold >= 12 && state.selfArmorTier < 2) {
                adv.buyNow = "BUY NOW: Iron Armor (12g)";
            } else if (totGold >= 3 && state.gappleCount == 0) {
                adv.buyNow = "BUY NOW: Golden Apple (3g)";
            } else if (state.iron >= 40 && state.fireballCount == 0) {
                adv.buyNow = "BUY NOW: Fireball (40i)";
            } else if (state.iron >= 20 && !state.hasShears) {
                adv.buyNow = "BUY NOW: Shears (20i)";
            } else if (protCost > 0 && totDia == protCost - 1) {
                adv.saveFor = "SAVE FOR: 1 Dia from Prot " + roman(state.teamProtLevel + 1);
            }
        }

        // Heavy carried loot override
        if (state.diamonds >= 4 || state.emeralds >= 2 || state.gold >= 16) {
            adv.urgentSpend = true;
        }

        adv.hasRecommendation = !adv.buyNow.isEmpty() || !adv.phaseBlunder.isEmpty();
        return adv;
    }

    public static int nextTrapCost(int activeTraps) {
        if (activeTraps <= 0) return 1;
        if (activeTraps == 1) return 2;
        return 4;
    }

    public static int nextProtCost(int queue, int curLvl) {
        if (curLvl >= 4) return -1;
        if (queue == CoachMatchState.QUEUE_1S_2S) {
            return (curLvl == 0) ? 2 : (curLvl == 1 ? 4 : (curLvl == 2 ? 8 : 16));
        }
        return (curLvl == 0) ? 5 : (curLvl == 1 ? 10 : (curLvl == 2 ? 20 : 30));
    }

    private static String roman(int n) {
        if (n >= 4) return "IV";
        if (n == 3) return "III";
        if (n == 2) return "II";
        return "I";
    }
}
