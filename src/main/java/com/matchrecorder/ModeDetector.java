package com.matchrecorder;

import java.util.*;

/** Works out which mode you were playing from what you actually did, plus server / scoreboard hints. */
public final class ModeDetector {
    public record Result(Mode mode, List<String> reasons, boolean confident) {}

    private static void add(EnumMap<Mode, Double> score, EnumMap<Mode, List<String>> why, Mode m, double w, String text) {
        if (w <= 0) return;
        score.merge(m, w, Double::sum);
        why.get(m).add(text);
    }

    public static Result detect(Recording r) {
        EnumMap<Mode, Double> score = new EnumMap<>(Mode.class);
        EnumMap<Mode, List<String>> why = new EnumMap<>(Mode.class);
        for (Mode m : Mode.values()) { score.put(m, 0.0); why.put(m, new ArrayList<>()); }

        double combat = Math.max(1, r.combatTicks);
        double axeShare = r.holdTicks.getOrDefault("axe", 0) / combat;
        double swordShare = r.holdTicks.getOrDefault("sword", 0) / combat;
        double maceShare = r.holdTicks.getOrDefault("mace", 0) / combat;
        double spearShare = r.holdTicks.getOrDefault("spear", 0) / combat;
        int axeHits = r.hitsByWeapon.getOrDefault("axe", 0);
        int swordHits = r.hitsByWeapon.getOrDefault("sword", 0);

        int crystals = r.used("End crystal"), carts = r.used("TNT minecart");
        int rails = r.used("Rail") + r.used("Activator rail");
        int splash = r.used("Splash potion");
        int lava = r.used("Lava bucket"), web = r.used("Cobweb"), heads = r.used("Golden head");
        int gaps = r.used("Golden apple") + r.used("Enchanted golden apple");
        int wind = r.used("Wind charge");

        add(score, why, Mode.CRYSTAL, crystals * 2.0, "placed " + crystals + " end crystal(s)");
        add(score, why, Mode.CRYSTAL, r.crystalClicks * 1.5, "hit " + r.crystalClicks + " crystal(s)");
        add(score, why, Mode.CART, carts * 5.0, "placed " + carts + " TNT minecart(s)");
        add(score, why, Mode.CART, Math.min(rails, 4) * 1.5, "placed rails");
        add(score, why, Mode.MACE, r.maceHits * 4.0, "hit " + r.maceHits + " time(s) with a mace");
        add(score, why, Mode.MACE, maceShare * 10, "held a mace " + Math.round(maceShare * 100) + "% of the fight");
        add(score, why, Mode.MACE, wind * 2.0, "used " + wind + " wind charge(s)");
        add(score, why, Mode.SPEAR, r.spearHits * 4.0, "hit " + r.spearHits + " time(s) with a spear");
        add(score, why, Mode.SPEAR, spearShare * 10, "held a spear " + Math.round(spearShare * 100) + "% of the fight");
        add(score, why, Mode.AXE, axeShare * 8, "held an axe " + Math.round(axeShare * 100) + "% of the fight");
        add(score, why, Mode.AXE, axeHits * 2.0, "hit " + axeHits + " time(s) with an axe");
        add(score, why, Mode.AXE, r.shieldClicks * 2.0, "swung an axe at shields");
        add(score, why, Mode.SWORD, swordShare * 6, "held a sword " + Math.round(swordShare * 100) + "% of the fight");
        add(score, why, Mode.SWORD, swordHits * 1.5, "hit " + swordHits + " time(s) with a sword");
        add(score, why, Mode.POT, splash * 2.0, "threw " + splash + " splash potion(s)");
        add(score, why, Mode.UHC, lava * 4.0, "placed lava " + lava + " time(s)");
        add(score, why, Mode.UHC, web * 4.0, "placed " + web + " cobweb(s)");
        add(score, why, Mode.UHC, heads * 4.0, "ate " + heads + " golden head(s)");
        add(score, why, Mode.UHC, r.rodCasts * 1.5, "used a fishing rod");
        if (r.blocksPlaced >= 15) add(score, why, Mode.UHC, 2, "placed " + r.blocksPlaced + " blocks");
        if (gaps >= 2) add(score, why, Mode.UHC, gaps * 0.5, "ate golden apples");
        if (r.armor.equals("iron") || r.armor.equals("diamond")) add(score, why, Mode.UHC, 1, "wore " + r.armor + " armor");

        String h = r.hint == null ? "" : r.hint;
        String[][] hints = {
            {"uhc", "UHC"}, {"crystal", "CRYSTAL"}, {"cpvp", "CRYSTAL"}, {"cart", "CART"}, {"mace", "MACE"},
            {"spear", "SPEAR"}, {"sword", "SWORD"}, {"smp", "SMP"}, {"survival", "SMP"}
        };
        for (String[] hint : hints) {
            if (h.contains(hint[0])) add(score, why, Mode.valueOf(hint[1]), 6, "the server / scoreboard mentions \"" + hint[0] + "\"");
        }
        if (h.matches(".*\\baxe\\b.*")) add(score, why, Mode.AXE, 6, "the server / scoreboard mentions \"axe\"");
        if (h.matches(".*(\\bpots?\\b|nethpot|npot).*")) add(score, why, Mode.POT, 6, "the server / scoreboard mentions pots");

        Mode best = Mode.SWORD;
        double bestScore = -1;
        for (Mode m : Mode.values()) {
            if (score.get(m) > bestScore) { bestScore = score.get(m); best = m; }
        }
        if (bestScore < 2) {
            return new Result(Mode.SWORD,
                new ArrayList<>(List.of("Not enough mode-specific actions to be sure, so it defaulted to Sword PvP.")), false);
        }
        List<String> reasons = new ArrayList<>();
        List<String> w = why.get(best);
        for (int i = 0; i < Math.min(3, w.size()); i++) reasons.add(w.get(i));
        return new Result(best, reasons, bestScore >= 5);
    }
}
