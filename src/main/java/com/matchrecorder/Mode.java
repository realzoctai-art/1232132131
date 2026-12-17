package com.matchrecorder;

/** Every game mode the coach knows, and what it teaches in each. */
public enum Mode {
    SWORD("sword", "Sword PvP", "Sword skills", "trading hits, spacing, W-tap, crits, combos, movement"),
    AXE("axe", "Axe PvP", "Axe skills", "shield breaks, stun follow-ups, spacing, cooldown timing, crits"),
    MACE("mace", "Mace PvP", "Mace skills", "smash attacks, wind charges, attribute swapping, stun slams, shield handling"),
    SPEAR("spear", "Spear PvP", "Spear skills", "charge speed, reach and spacing, hit timing"),
    CRYSTAL("crystal", "Crystal PvP", "Crystal skills", "crystal place-and-break timing, totems, pearling, survival"),
    CART("cart", "Cart PvP", "Cart skills", "cart setup and timing, pearling, totems, escaping blasts"),
    POT("pot", "Pot PvP", "Pot skills", "potion timing and aim, healing, pearls, strafing"),
    UHC("uhc", "UHC", "UHC skills", "lava, cobwebs, golden apples, rods and bows, shield breaks, stuns, consistency"),
    SMP("smp", "SMP / Survival", "SMP skills", "healing and eating, totems, pearls and escapes, picking your fights");

    public final String id, label, skills, covers;

    Mode(String id, String label, String skills, String covers) {
        this.id = id; this.label = label; this.skills = skills; this.covers = covers;
    }

    /** Returns null for "" (auto) or unknown ids. */
    public static Mode byId(String id) {
        if (id == null || id.isEmpty()) return null;
        for (Mode m : values()) if (m.id.equals(id)) return m;
        return null;
    }

    /** Cycles Auto -> Sword -> Axe -> ... -> SMP -> Auto. */
    public static String nextOverride(String current) {
        Mode cur = byId(current);
        if (cur == null) return values()[0].id;
        int n = cur.ordinal() + 1;
        return n >= values().length ? "" : values()[n].id;
    }
}
