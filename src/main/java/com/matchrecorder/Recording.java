package com.matchrecorder;

import java.util.*;

/** One recorded match. Raw numbers only; the analysis is computed from these when you open it. */
public class Recording {
    public String id;
    public long startedAt;
    public int ticks;
    public String server = "";
    public String opponent = "";
    public boolean died;
    public int kills;

    public int hitsLanded, hitsTaken;
    public int combatSwings, combatClicks;
    public int crits, sprintHits;
    public int maxCombo, maxTakenStreak, peakCps;
    public int combatTicks, stillCombatTicks, lowHealthTicks;
    public double damageTaken, hitDistanceSum;

    public List<Float> health = new ArrayList<>();
    public Map<String, Integer> used = new LinkedHashMap<>();
    public List<Event> events = new ArrayList<>();

    public static class Event {
        public int t;
        public String kind;
        public String text;
        public Event(int t, String kind, String text) { this.t = t; this.kind = kind; this.text = text; }
    }

    public static final Set<String> HEALING = Set.of("Golden apple", "Enchanted golden apple", "Potion", "Splash potion");

    public double seconds() { return Math.max(1, ticks / 20.0); }
    public double combatSeconds() { return combatTicks / 20.0; }
    public double accuracy() { return combatSwings == 0 ? 0 : Math.min(1.0, (double) hitsLanded / combatSwings); }
    public double critRate() { return hitsLanded == 0 ? 0 : (double) crits / hitsLanded; }
    public double sprintHitRate() { return hitsLanded == 0 ? 0 : (double) sprintHits / hitsLanded; }
    public double avgCps() { return combatSeconds() < 1 ? 0 : combatClicks / combatSeconds(); }
    public double stillRate() { return combatTicks == 0 ? 0 : (double) stillCombatTicks / combatTicks; }
    public double avgReach() { return hitsLanded == 0 ? 0 : hitDistanceSum / hitsLanded; }
    public int heals() {
        int n = 0;
        for (Map.Entry<String, Integer> e : used.entrySet()) if (HEALING.contains(e.getKey())) n += e.getValue();
        return n;
    }

    public static String fmt(int totalSeconds) {
        return (totalSeconds / 60) + ":" + String.format("%02d", totalSeconds % 60);
    }
}
