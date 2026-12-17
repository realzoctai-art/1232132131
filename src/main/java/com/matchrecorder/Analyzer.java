package com.matchrecorder;

import com.matchrecorder.Analysis.Insight;
import com.matchrecorder.Analysis.Sev;

import java.util.Comparator;
import java.util.Locale;
import java.util.Map;

/** Turns raw match numbers into a score, sub-scores and plain-English advice. */
public final class Analyzer {
    private static int clamp(double v) { return (int) Math.round(Math.max(0, Math.min(100, v))); }
    private static String pct(double v) { return Math.round(v * 100) + "%"; }

    public static Analysis analyze(Recording r) {
        Analysis a = new Analysis();
        int hl = r.hitsLanded, ht = r.hitsTaken, total = hl + ht;
        double trade = total == 0 ? 0.5 : (double) hl / total;
        double acc = r.accuracy(), crit = r.critRate(), sprint = r.sprintHitRate(), still = r.stillRate();
        double lowSecs = r.lowHealthTicks / 20.0;
        int heals = r.heals();
        double heartsPerMin = r.damageTaken / 2.0 / Math.max(r.seconds() / 60.0, 0.25);

        // ---- scores ----
        int sTrade = total < 3 ? 50 : clamp((trade - 0.2) / 0.6 * 100);
        int sAim = r.combatSwings < 5 ? 50 : clamp(acc / 0.7 * 100);
        int sMove = r.combatTicks < 60 ? 50 : clamp(0.6 * (100 - still * 250) + 0.4 * sprint * 100);
        int sSurv = clamp(100 - heartsPerMin * 4 - (heals == 0 ? lowSecs * 3 : lowSecs * 1.5) - (r.died ? 20 : 0));
        a.scores.put("Combat trading", sTrade);
        a.scores.put("Aim & accuracy", sAim);
        a.scores.put("Movement", sMove);
        a.scores.put("Survival", sSurv);
        double score = sTrade * 0.4 + sAim * 0.2 + sMove * 0.2 + sSurv * 0.2;
        if (r.kills > 0 && !r.died) score += 5;
        a.score = clamp(score);
        a.grade = a.score >= 90 ? "S" : a.score >= 80 ? "A" : a.score >= 65 ? "B" : a.score >= 50 ? "C" : "D";

        // ---- not enough data ----
        if (total == 0 && r.combatSwings < 3) {
            a.insights.add(new Insight(Sev.INFO, "Not much combat was recorded",
                "Only fights against other players are analysed. Press the record key right before you engage, and stop it after the fight."));
        }

        // ---- trading ----
        if (total >= 4) {
            if (trade < 0.4) a.insights.add(new Insight(Sev.BAD, "You took more hits than you gave (" + hl + " - " + ht + ")",
                "Win the first hit: approach with a sprint and hit as you close the gap, then back off out of their reach. Strafe side to side instead of walking straight at them, and W-tap (release W for a split second) after each hit so your sprint resets and they get knocked back further."));
            else if (trade >= 0.6) a.insights.add(new Insight(Sev.GOOD, "You won the trades (" + hl + " - " + ht + ")",
                "Keep that pressure up. Hit, then keep your distance so they can't hit back."));
            else a.insights.add(new Insight(Sev.WARN, "Trades were roughly even (" + hl + " - " + ht + ")",
                "To pull ahead, focus on spacing: stay just outside their reach, step in for a hit, and step back out before they can swing."));
        }

        // ---- accuracy ----
        if (r.combatSwings >= 8) {
            if (acc < 0.35) a.insights.add(new Insight(Sev.BAD, "Most of your swings missed (" + pct(acc) + " accuracy)",
                "You're swinging out of range or too early. You can only hit within about 3 blocks, so wait until they're in range and keep your crosshair on their body. If your server uses 1.9+ combat, wait for the attack cooldown to refill before swinging."));
            else if (acc < 0.55) a.insights.add(new Insight(Sev.WARN, "Accuracy could be better (" + pct(acc) + ")",
                "Track your opponent's movement with your crosshair rather than clicking at where they were. Smaller, controlled mouse movements beat big flicks."));
            else if (acc >= 0.65) a.insights.add(new Insight(Sev.GOOD, "Great aim (" + pct(acc) + " of swings landed)",
                "Your swings are well timed. Keep clicking only when you're in range."));
        }
        if (r.avgCps() > 12 && acc < 0.5) a.insights.add(new Insight(Sev.WARN, "You click faster than you need to (" + String.format(Locale.ROOT, "%.1f", r.avgCps()) + " clicks/sec)",
            "Extra clicks don't deal extra damage because of the hit cooldown on most servers. Slow down, aim, and let each hit count."));

        // ---- crits, combos, sprint, spacing ----
        if (hl >= 5) {
            if (crit < 0.15) a.insights.add(new Insight(Sev.WARN, "Almost no critical hits (" + pct(crit) + ")",
                "A hit made while falling deals about 50% more damage. Jump just before you swing so you hit on the way down. Don't hold sprint while doing it; a crit needs you to not be sprinting on most versions."));
            else if (crit >= 0.4) a.insights.add(new Insight(Sev.GOOD, "Good critical hit rate (" + pct(crit) + ")",
                "Landing crits is a big damage boost. Keep timing your jumps."));
            if (sprint < 0.5) a.insights.add(new Insight(Sev.WARN, "You often hit without sprinting (" + pct(sprint) + " sprint hits)",
                "A sprint hit pushes the enemy back further, which makes it harder for them to hit you. Run at them and tap W between hits."));
            double reach = r.avgReach();
            if (reach < 2.0) a.insights.add(new Insight(Sev.WARN, "You fight too close (average hit distance " + String.format(Locale.ROOT, "%.1f", reach) + " blocks)",
                "Standing right in their face gives them easy hits too. Try to hit from around 2.5 to 3 blocks, where you can reach them but it's harder for them to reach you."));
            else if (reach >= 2.6) a.insights.add(new Insight(Sev.GOOD, "Good spacing (hits from " + String.format(Locale.ROOT, "%.1f", reach) + " blocks)",
                "You're hitting from range, which makes you harder to hit."));
        }
        if (r.maxCombo >= 4) a.insights.add(new Insight(Sev.GOOD, "Best combo: " + r.maxCombo + " hits in a row",
            "Nice. Combos win fights because the enemy can't hit back while you chain hits."));
        else if (hl >= 5 && r.maxCombo <= 1) a.insights.add(new Insight(Sev.WARN, "You never chained hits",
            "After landing a hit, keep sprinting forward and hit again right when your cooldown is ready. Strafing with them stops them escaping."));
        if (r.maxTakenStreak >= 4) a.insights.add(new Insight(Sev.BAD, "They hit you " + r.maxTakenStreak + " times in a row",
            "When you're getting combo'd, don't just stand there. Jump and strafe sideways to break their hits, or use a shield, ender pearl or other escape to reset the fight."));

        // ---- movement ----
        if (r.combatSeconds() >= 5) {
            if (still > 0.30) a.insights.add(new Insight(Sev.BAD, "You stood still for " + pct(still) + " of the fight",
                "Standing still makes you an easy target. Keep strafing left and right, and mix in jumps, so they can't predict where you'll be."));
            else if (still < 0.15) a.insights.add(new Insight(Sev.GOOD, "You kept moving (" + pct(still) + " standing still)",
                "Constant movement makes you hard to hit."));
        }

        // ---- health / healing ----
        if (lowSecs >= 4) {
            if (heals == 0) a.insights.add(new Insight(Sev.BAD, "You spent " + Math.round(lowSecs) + "s under 3 hearts and never healed",
                "Heal earlier. When you drop below about 5 hearts, back away first, then eat a golden apple or drink a potion. Waiting until the last heart is how fights are lost."));
            else a.insights.add(new Insight(Sev.WARN, "You spent " + Math.round(lowSecs) + "s under 3 hearts",
                "You did heal, but late. Try healing at around 5 hearts instead of 2, and disengage before you eat."));
        } else if (heals > 0) {
            a.insights.add(new Insight(Sev.GOOD, "You healed in time",
                "You used healing items without dropping dangerously low."));
        }

        // ---- result ----
        if (r.died) {
            String why = (lowSecs >= 3 && heals == 0) ? "You died while low on health without healing; heal sooner."
                : trade < 0.5 ? "You lost more trades than you won; work on spacing and first hits."
                : "Review the red items above; fixing the first one will change your next match the most.";
            a.insights.add(new Insight(Sev.BAD, "You died", why));
        } else if (r.kills > 0) {
            a.insights.add(new Insight(Sev.GOOD, "You got " + r.kills + " kill" + (r.kills > 1 ? "s" : "") + " and survived",
                "Well done."));
        }

        if (!r.used.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, Integer> e : r.used.entrySet()) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(e.getValue()).append("x ").append(e.getKey());
            }
            a.insights.add(new Insight(Sev.INFO, "Items used", sb.toString()));
        }

        java.util.List<Insight> coached = new java.util.ArrayList<>();
        for (Insight i : a.insights) {
            boolean problem = i.sev() == Sev.BAD || i.sev() == Sev.WARN;
            coached.add(problem ? new Insight(i.sev(), i.title(), i.tip(), Coach.drillFor(i.title())) : i);
        }
        a.insights.clear();
        a.insights.addAll(coached);
        a.insights.sort(Comparator.comparingInt(i -> i.sev().ordinal()));
        return a;
    }
}
