package com.matchrecorder;

import com.matchrecorder.Analysis.Drill;

/** The built-in teacher: maps each mistake to a concrete practice routine with a goal you can re-check. */
public final class Coach {
    private Coach() {}

    public static Drill drillFor(String title) {
        if (title.startsWith("You took more hits") || title.startsWith("Trades were roughly even"))
            return new Drill("First hits & spacing", 6,
                "Do 1v1s with a friend or on a duels server. Rounds 1-5: your only goal is to land the first hit (sprint in, hit, step back out of reach). "
                + "Rounds 6-10: after EVERY hit, tap W and back-step before they swing. Goal: first hit in 3 of 5 rounds. Re-check: your hits landed vs taken in the next recording.");
        if (title.startsWith("Most of your swings missed") || title.startsWith("Accuracy could be better"))
            return new Drill("Aim & range control", 5,
                "In a creative world, fight a zombie or a friend who keeps strafing. Only swing when your crosshair is on their body and they are in range; if you miss twice, stop and re-aim. "
                + "Do 3 minutes, counting hits and swings. Goal: 60% of swings land. Re-check: swing accuracy in your next recording.");
        if (title.startsWith("You click faster"))
            return new Drill("Click control", 3,
                "Fight a mob for 3 minutes clicking only when the attack bar is full (about 1.7 clicks per second on 1.9+). On 1.8-style servers, keep a steady 8-10 clicks per second while still tracking the target. "
                + "Goal: your accuracy stays above 55% while you click slower.");
        if (title.startsWith("Almost no critical hits"))
            return new Drill("Crit timing", 4,
                "Hit a zombie: jump, and swing just as you start falling (you'll see the crit sparkles). Don't sprint during the jump. Do 20 attempts. "
                + "Goal: 15 of 20 are crits. Re-check: crit rate of 40%+ in your next recording.");
        if (title.startsWith("You often hit without sprinting"))
            return new Drill("Sprint hits & W-tap", 4,
                "On a mob in an open area: sprint in, hit, release W for a split second, press it again, hit again. Repeat for 3 minutes without stopping your sprint between hits. "
                + "Goal: 80%+ of hits while sprinting.");
        if (title.startsWith("You fight too close"))
            return new Drill("Spacing", 5,
                "Duel a friend with one rule: you may only hit from the edge of your reach (about 3 blocks) and must step back after every hit. Losing the round for standing too close counts. "
                + "Goal: average hit distance 2.6+ blocks in your next recording.");
        if (title.startsWith("You never chained hits"))
            return new Drill("Combo chains", 5,
                "On a mob in a flat open space: sprint-hit, tap W, and hit again the moment your cooldown is ready, aiming for 5 hits before it can hit you. "
                + "Do 10 attempts. Goal: reach a 5-hit combo in half of them.");
        if (title.startsWith("They hit you"))
            return new Drill("Breaking combos", 6,
                "Have a friend chase and hit you for 3 minutes while you only defend: jump, strafe, and change direction every second. Then practice throwing an ender pearl away from them as an escape. "
                + "Goal: they land fewer than 3 hits in a row.");
        if (title.startsWith("You stood still"))
            return new Drill("Constant strafing", 4,
                "In every duel for the next 10 minutes, keep an A / D rhythm (switch direction about every half second) with a jump every few seconds. Never stand still while an enemy is within 8 blocks. "
                + "Goal: under 15% standing still in your next recording.");
        if (title.startsWith("You spent"))
            return new Drill("Healing discipline", 5,
                "Put your golden apple and potions on hotbar slots you can hit without looking. Practice 20 times: sprint away, switch, eat or drink, switch back. "
                + "In your next fights, use this rule: under 5 hearts means disengage first, then heal.");
        if (title.startsWith("You died"))
            return new Drill("Fix your top mistake", 10,
                "Pick the first red item in this review and run its drill for 10 minutes before your next match. Then record again and compare the two scores.");
        return null;
    }
}
