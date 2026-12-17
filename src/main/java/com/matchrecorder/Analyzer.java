package com.matchrecorder;

import com.matchrecorder.Analysis.Drill;
import com.matchrecorder.Analysis.Insight;
import com.matchrecorder.Analysis.Sev;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Detects the mode, then scores the match and writes advice for ONLY the mechanics that matter in that mode.
 */
public final class Analyzer {
    private static int clamp(double v) { return (int) Math.round(Math.max(0, Math.min(100, v))); }
    private static String pct(double v) { return Math.round(v * 100) + "%"; }
    private static String f1(double v) { return String.format(Locale.ROOT, "%.1f", v); }
    private static Drill d(String topic, int mins, String text) { return new Drill(topic, mins, text); }
    private static void add(Analysis a, Sev s, String title, String tip, Drill drill) {
        a.insights.add(new Insight(s, title, tip, drill));
    }

    public static Analysis analyze(Recording r) {
        Analysis a = new Analysis();

        // ---- 1. which mode? ----
        Mode override = Mode.byId(r.modeOverride);
        Mode mode;
        if (override != null) {
            mode = override;
            a.auto = false;
            a.modeReasons.add("You picked this mode.");
        } else {
            ModeDetector.Result res = ModeDetector.detect(r);
            mode = res.mode();
            a.auto = true;
            a.modeReasons.addAll(res.reasons());
        }
        a.mode = mode;

        boolean melee = mode != Mode.CRYSTAL && mode != Mode.CART;
        boolean critMode = mode == Mode.SWORD || mode == Mode.AXE || mode == Mode.UHC || mode == Mode.SMP || mode == Mode.POT;
        boolean sprintMode = critMode || mode == Mode.SPEAR;

        int hl = r.hitsLanded, ht = r.hitsTaken, total = hl + ht;
        double trade = total == 0 ? 0.5 : (double) hl / total;
        double acc = r.accuracy(), crit = r.critRate(), sprint = r.sprintHitRate(), still = r.stillRate();
        double lowSecs = r.lowHealthTicks / 20.0;
        int heals = r.heals();
        double heartsPerMin = r.damageTaken / 2.0 / Math.max(r.seconds() / 60.0, 0.25);
        List<Integer> mech = new ArrayList<>(); // scores of the mode-specific mechanics

        // ---- 2. universal: trading ----
        if (total == 0 && r.combatSwings < 3 && r.crystalClicks == 0) {
            add(a, Sev.INFO, "Not much combat was recorded",
                "Only fights against other players are analysed. Press the record key right before you engage, and stop it after the fight.", null);
        }
        if (total >= 4) {
            if (trade < 0.4) add(a, Sev.BAD, "You took more hits than you gave (" + hl + " - " + ht + ")",
                "Win the first exchange: close the gap on your terms, land the opening hit, then leave their reach before they can answer. Strafe instead of walking straight at them.", null);
            else if (trade >= 0.6) add(a, Sev.GOOD, "You won the trades (" + hl + " - " + ht + ")",
                "Keep that pressure up. Hit, then keep your distance so they can't hit back.", null);
            else add(a, Sev.WARN, "Trades were roughly even (" + hl + " - " + ht + ")",
                "To pull ahead, focus on spacing and timing: take the first hit and deny them their turn.", null);
        }

        // ---- 3. melee fundamentals (not for crystal / cart) ----
        if (melee) {
            if (r.combatSwings >= 5) mech.add(clamp(acc / 0.7 * 100));
            if (r.combatSwings >= 8) {
                if (acc < 0.35) add(a, Sev.BAD, "Most of your swings missed (" + pct(acc) + " accuracy)",
                    "You're swinging out of range or too early. You can only hit within about 3 blocks, so wait until they're in range and keep your crosshair on their body. If your server uses 1.9+ combat, wait for the attack cooldown to refill before swinging.", null);
                else if (acc < 0.55) add(a, Sev.WARN, "Accuracy could be better (" + pct(acc) + ")",
                    "Track your opponent's movement with your crosshair rather than clicking at where they were. Smaller, controlled mouse movements beat big flicks.", null);
                else if (acc >= 0.65) add(a, Sev.GOOD, "Great aim (" + pct(acc) + " of swings landed)",
                    "Your swings are well timed. Keep clicking only when you're in range.", null);
            }
            double cpsLimit = (mode == Mode.AXE || mode == Mode.MACE || mode == Mode.SPEAR) ? 6 : 12;
            if (r.avgCps() > cpsLimit && acc < 0.5) add(a, Sev.WARN, "You click faster than you need to (" + f1(r.avgCps()) + " clicks/sec)",
                "Extra clicks don't deal extra damage because of the hit cooldown. Slow down, aim, and let each hit count.", null);

            if (critMode && hl >= 5) {
                if (crit < 0.15) add(a, Sev.WARN, "Almost no critical hits (" + pct(crit) + ")",
                    "A hit made while falling deals about 50% more damage. Jump just before you swing so you hit on the way down. Don't hold sprint while doing it; a crit needs you to not be sprinting on most versions.", null);
                else if (crit >= 0.4) add(a, Sev.GOOD, "Good critical hit rate (" + pct(crit) + ")",
                    "Landing crits is a big damage boost. Keep timing your jumps.", null);
            }
            if (sprintMode && hl >= 5 && sprint < 0.5) add(a, Sev.WARN, "You often hit without sprinting (" + pct(sprint) + " sprint hits)",
                "A sprint hit pushes the enemy back further, which makes it harder for them to hit you. Run at them and tap W between hits.", null);

            if (hl >= 5 && mode != Mode.MACE) {
                double reach = r.avgReach();
                double closeLimit = mode == Mode.SPEAR ? 3.0 : 2.0;
                if (reach < closeLimit) add(a, Sev.WARN, "You fight too close (average hit distance " + f1(reach) + " blocks)",
                    mode == Mode.SPEAR
                        ? "A spear reaches further than a sword. Staying at the edge of that reach lets you hit while they can't."
                        : "Standing right in their face gives them easy hits too. Try to hit from around 2.5 to 3 blocks, where you can reach them but it's harder for them to reach you.", null);
                else if (reach >= 2.6) add(a, Sev.GOOD, "Good spacing (hits from " + f1(reach) + " blocks)",
                    "You're hitting from range, which makes you harder to hit.", null);
            }
            if (r.maxCombo >= 4) add(a, Sev.GOOD, "Best combo: " + r.maxCombo + " hits in a row",
                "Nice. Combos win fights because the enemy can't hit back while you chain hits.", null);
            else if (hl >= 5 && r.maxCombo <= 1 && mode != Mode.MACE) add(a, Sev.WARN, "You never chained hits",
                "After landing a hit, keep sprinting forward and hit again right when your cooldown is ready. Strafing with them stops them escaping.", null);
        }
        if (r.maxTakenStreak >= 4) add(a, Sev.BAD, "They hit you " + r.maxTakenStreak + " times in a row",
            "When you're getting combo'd, don't just stand there. Jump and strafe sideways to break their hits, or use a shield, ender pearl or other escape to reset the fight.", null);

        // ---- 4. universal: movement ----
        if (r.combatSeconds() >= 5) {
            if (still > 0.30) add(a, Sev.BAD, "You stood still for " + pct(still) + " of the fight",
                "Standing still makes you an easy target. Keep strafing left and right, and mix in jumps, so they can't predict where you'll be.", null);
            else if (still < 0.15) add(a, Sev.GOOD, "You kept moving (" + pct(still) + " standing still)",
                "Constant movement makes you hard to hit.", null);
        }

        // ---- 5. universal: consistency over the match ----
        int windows = (int) Math.ceil(r.ticks / 200.0);
        if (windows >= 3 && total >= 6) {
            int[] landed = new int[windows], taken = new int[windows];
            for (int t : r.hitTicks) landed[Math.min(windows - 1, t / 200)]++;
            for (int t : r.takenTicks) taken[Math.min(windows - 1, t / 200)]++;
            int active = 0, good = 0, firstNet = 0, secondNet = 0;
            for (int i = 0; i < windows; i++) {
                int net = landed[i] - taken[i];
                if (landed[i] + taken[i] > 0) { active++; if (net >= 0) good++; }
                if (i < windows / 2) firstNet += net; else secondNet += net;
            }
            if (active >= 3) {
                double rate = (double) good / active;
                mech.add(clamp(rate * 100));
                if (rate < 0.4) add(a, Sev.BAD, "Inconsistent: you only won " + good + " of " + active + " ten-second stretches",
                    "Your level swings a lot. Slow down after losing an exchange, reset your spacing, and play the same simple pattern every fight instead of improvising.",
                    d("Consistency", 6, "Play 10 duels where you ONLY use one plan (for example: first hit, back off, repeat). No fancy moves. Goal: win at least 60% of the ten-second stretches in your next recording."));
                else if (rate >= 0.7) add(a, Sev.GOOD, "Consistent (won " + good + " of " + active + " stretches)",
                    "You held your level through the whole match.", null);
            }
            if (secondNet <= firstNet - 4) add(a, Sev.WARN, "You faded late in the match",
                "Your trades got worse in the second half. That's usually tilt or rushing; keep your pace and keep healing on time.", null);
        }

        // ---- 6. universal: health ----
        if (lowSecs >= 4) {
            if (heals == 0) add(a, Sev.BAD, "You spent " + Math.round(lowSecs) + "s under 3 hearts and never healed",
                "Heal earlier. When you drop below about 5 hearts, back away first, then eat a golden apple or drink a potion. Waiting until the last heart is how fights are lost.", null);
            else add(a, Sev.WARN, "You spent " + Math.round(lowSecs) + "s under 3 hearts",
                "You did heal, but late. Try healing at around 5 hearts instead of 2, and disengage before you eat.", null);
        } else if (heals > 0) {
            add(a, Sev.GOOD, "You healed in time", "You used healing items without dropping dangerously low.", null);
        }
        if (r.earlyHeals >= 2) add(a, Sev.WARN, "You healed " + r.earlyHeals + " times while almost at full health",
            "Healing at full health gives the enemy a free window. It's fine before a fight (for absorption), but in a fight heal when you're around 5 to 8 hearts, after you've backed out of range.",
            d("Heal timing", 5, "In your next 10 fights, don't use a heal until you're under 8 hearts and have stepped out of reach. Goal: zero heals at full health in your next recording."));

        // ---- 7. shield, totem, pearl handling ----
        if (melee) shields(r, a, mech, mode);
        extras(r, a, mech, mode);

        // ---- 8. mode-specific packs ----
        switch (mode) {
            case AXE -> packAxe(r, a, mech);
            case MACE -> packMace(r, a, mech);
            case SPEAR -> packSpear(r, a, mech);
            case CRYSTAL -> packCrystal(r, a, mech);
            case CART -> packCart(r, a, mech);
            case POT -> packPot(r, a, mech);
            case UHC -> packUhc(r, a, mech);
            case SMP -> packSmp(r, a, mech);
            default -> {}
        }

        // ---- 9. result + details ----
        if (r.died) {
            String why = (lowSecs >= 3 && heals == 0) ? "You died while low on health without healing; heal sooner."
                : trade < 0.5 ? "You lost more trades than you won; work on spacing and first hits."
                : "Review the red items above; fixing the first one will change your next match the most.";
            add(a, Sev.BAD, "You died", why, null);
        } else if (r.kills > 0) {
            add(a, Sev.GOOD, "You got " + r.kills + " kill" + (r.kills > 1 ? "s" : "") + " and survived", "Well done.", null);
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : r.used.entrySet()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(e.getValue()).append("x ").append(e.getKey());
        }
        if (r.blocksPlaced > 0) { if (sb.length() > 0) sb.append(", "); sb.append(r.blocksPlaced).append(" blocks placed"); }
        if (r.rodCasts > 0) { if (sb.length() > 0) sb.append(", "); sb.append(r.rodCasts).append(" rod uses"); }
        if (sb.length() > 0) add(a, Sev.INFO, "Items used", sb.toString(), null);

        // ---- 10. scores ----
        int sTrade = total < 3 ? 50 : clamp((trade - 0.2) / 0.6 * 100);
        int sMode = mech.isEmpty() ? 50 : clamp(mech.stream().mapToInt(Integer::intValue).average().orElse(50));
        int sMove = r.combatTicks < 60 ? 50 : clamp(100 - still * 250);
        int sSurv = clamp(100 - heartsPerMin * 4 - (heals == 0 ? lowSecs * 3 : lowSecs * 1.5) - (r.died ? 20 : 0));
        a.scores.put("Combat trading", sTrade);
        a.scores.put(mode.skills, sMode);
        a.scores.put("Movement", sMove);
        a.scores.put("Survival", sSurv);
        double score = sTrade * 0.35 + sMode * 0.30 + sMove * 0.15 + sSurv * 0.20;
        if (r.kills > 0 && !r.died) score += 5;
        a.score = clamp(score);
        a.grade = a.score >= 90 ? "S" : a.score >= 80 ? "A" : a.score >= 65 ? "B" : a.score >= 50 ? "C" : "D";

        // ---- 11. attach the generic coach drills to anything that doesn't have one ----
        List<Insight> coached = new ArrayList<>();
        for (Insight i : a.insights) {
            boolean problem = i.sev() == Sev.BAD || i.sev() == Sev.WARN;
            coached.add(problem && i.drill() == null ? new Insight(i.sev(), i.title(), i.tip(), Coach.drillFor(i.title())) : i);
        }
        a.insights.clear();
        a.insights.addAll(coached);
        a.insights.sort(Comparator.comparingInt(i -> i.sev().ordinal()));
        return a;
    }

    // ================================================================== shared checks

    /** Shield breaking, stunning and playing into shields (any melee mode). */
    private static void shields(Recording r, Analysis a, List<Integer> mech, Mode mode) {
        if (r.shieldClicks >= 2) {
            double br = (double) r.shieldBreaks / r.shieldClicks;
            mech.add(clamp(br / 0.6 * 100));
            if (br < 0.4) add(a, Sev.WARN, "Most axe swings at a shield didn't break it (" + r.shieldBreaks + " of " + r.shieldClicks + ", estimated)",
                "An axe only disables a shield when the swing is fully charged and the shield is facing you. Wait for the attack bar to fill before swinging at a blocking opponent, and hit from the side or while they turn.",
                d("Shield breaking", 5, "Duel a friend who holds a shield up the whole time. Only swing your axe at full charge, and aim at their body, not past it. Do 20 swings. Goal: 60% of your swings break the shield."));
            else add(a, Sev.GOOD, "You broke " + r.shieldBreaks + " of " + r.shieldClicks + " shields (estimated)",
                "Good axe timing against blocking opponents.", null);
        }
        if (r.shieldBreaks >= 1) {
            if (mode == Mode.MACE) {
                if (r.stunSlams == 0) {
                    mech.add(30);
                    add(a, Sev.WARN, "You broke a shield but never slammed them while stunned",
                        "A broken shield gives you about 5 seconds where they can't block. That's your window for a mace smash: launch up with a wind charge, then fall onto them while the shield is down.",
                        d("Stun slam", 8, "With a friend holding a shield: break it with the axe, swap to the mace the same moment, wind-charge up and smash down inside 5 seconds. Do 10 tries. Goal: land the smash in 6 of 10."));
                } else {
                    mech.add(90);
                    add(a, Sev.GOOD, "You landed " + r.stunSlams + " stun slam" + (r.stunSlams > 1 ? "s" : ""),
                        "Breaking the shield and punishing with the mace is the strongest combo in this mode.", null);
                }
            } else if (r.stunFollowups == 0) {
                mech.add(30);
                add(a, Sev.WARN, "You broke a shield but never followed up",
                    "When a shield breaks the opponent can't block for about 5 seconds. Swap to your best damage weapon right away and hit them while they're stunned.",
                    d("Stun follow-up", 5, "Practice the chain: axe breaks the shield, swap to your sword, land 3 hits before the stun ends. 15 reps with a friend. Goal: 3 hits inside the stun every time."));
            } else {
                mech.add(90);
                add(a, Sev.GOOD, "You punished " + r.stunFollowups + " time" + (r.stunFollowups > 1 ? "s" : "") + " after breaking a shield",
                    "Great stun follow-ups.", null);
            }
        }
        if (r.swingsIntoShield >= 3) add(a, Sev.WARN, "You hit into a raised shield " + r.swingsIntoShield + " times",
            "Swinging a sword or mace into a raised shield does nothing. Carry an axe to disable it, wait for them to lower it, or go around the side.",
            d("Playing around shields", 5, "Fight someone who blocks constantly. Rule: if their shield is up, don't swing. Use your axe to break it, then swap. Goal: under 2 wasted swings per fight."));
        if (r.myShieldBroken >= 1 && r.stunnedHits >= 2) add(a, Sev.WARN, "Your shield was disabled and you got hit " + r.stunnedHits + " times while stunned",
            "When your shield is broken, don't stand and tank. Back off, keep moving, and wait for it to come back before blocking again.",
            d("Surviving a stun", 4, "With a friend using an axe on you: when your shield breaks, immediately strafe and back away instead of blocking. 10 reps. Goal: take at most 1 hit per stun."));
    }

    /** Totems and pearls matter in several modes. */
    private static void extras(Recording r, Analysis a, List<Integer> mech, Mode mode) {
        int pops = r.used("Totem pop");
        int pearls = r.used("Ender pearl");
        boolean totemMode = mode == Mode.CRYSTAL || mode == Mode.CART || mode == Mode.MACE || mode == Mode.SMP || mode == Mode.POT;
        if (totemMode && pops >= 2) add(a, Sev.WARN, "You popped " + pops + " totems",
            "Each pop means you took lethal damage. After a pop, back out of range, put a new totem in your offhand straight away, and heal before you re-engage.",
            d("Totem discipline", 5, "Bind the offhand-swap key and practice pulling a totem into your offhand 30 times while a friend keeps hitting you. Goal: re-totem before the next hit lands."));
        else if (pops == 1) add(a, Sev.INFO, "You popped a totem once", "Make sure you re-equip a totem immediately after a pop.", null);

        boolean pearlMode = mode == Mode.CRYSTAL || mode == Mode.CART || mode == Mode.UHC || mode == Mode.SMP || mode == Mode.POT || mode == Mode.MACE;
        if (pearlMode && r.died && pearls == 0) {
            if (mode == Mode.CRYSTAL || mode == Mode.CART) mech.add(35);
            add(a, Sev.WARN, "You died without throwing a pearl",
                "A pearl is your reset button: throw one away from the fight to escape, or past them to re-engage. Throw it while you still have more than 5 hearts, not at the last second.",
                d("Pearl escapes", 6, "Have a friend chase you. Practice throwing a pearl onto a block behind cover or away from them: 15 reps, then add pressure. Goal: pearl before you drop under 5 hearts."));
        } else if ((mode == Mode.CRYSTAL || mode == Mode.CART) && pearls >= 1) {
            mech.add(85);
            add(a, Sev.GOOD, "You used pearls (" + pearls + ")", "Pearling to escape or re-engage is a core skill in this mode.", null);
        }
    }

    // ================================================================== mode packs

    private static void packAxe(Recording r, Analysis a, List<Integer> mech) {
        if (r.shieldClicks == 0 && r.swingsIntoShield == 0 && r.hitsLanded >= 3) {
            add(a, Sev.INFO, "No shields came up this fight",
                "Axe PvP is built around shields. If you face a blocker, charge your swing fully and hit their body to disable it, then swap to a sword for a follow-up.", null);
        }
        if (r.hitsLanded >= 3 && r.hitsByWeapon.size() < 2 && r.hitsByWeapon.containsKey("axe")) {
            add(a, Sev.INFO, "You only hit with the axe",
                "Many players carry an axe for shields and a sword for fast follow-up hits. Try swapping to your sword once the shield is down.", null);
        }
    }

    private static void packMace(Recording r, Analysis a, List<Integer> mech) {
        if (r.maceHits >= 1) {
            double sr = (double) r.maceSmashes / r.maceHits;
            mech.add(clamp(sr / 0.7 * 100));
            if (sr < 0.4) add(a, Sev.BAD, "Most mace hits weren't smash attacks (" + r.maceSmashes + " of " + r.maceHits + ")",
                "The mace only deals big damage when you fall more than about 1.5 blocks before the hit. Hitting from the ground makes it a weak weapon. Get height first (wind charge or a jump), then fall onto them.",
                d("Smash attacks", 8, "On a mob or friend: throw a wind charge at your feet, rise, then fall and hit them on the way down. 15 reps. Goal: 10 of 15 hits are smashes."));
            else add(a, Sev.GOOD, r.maceSmashes + " of " + r.maceHits + " mace hits were smash attacks",
                "You're using the fall bonus well.", null);
            if (r.maceSmashes >= 1) add(a, Sev.INFO, "Highest smash fell " + f1(r.maceMaxFall) + " blocks",
                "More fall distance means more damage, but a bigger fall also means more time in the air where they can dodge.", null);
        } else {
            mech.add(20);
            add(a, Sev.WARN, "You never landed a mace hit",
                "If you're playing mace, the damage all comes from smash attacks: rise with a wind charge, aim your landing, and fall onto them.",
                d("Mace basics", 8, "In a creative world: stand on a block, throw a wind charge down, and land on a zombie with the mace 15 times. Goal: land 10 smashes."));
        }
        if (r.used("Wind charge") == 0 && r.seconds() >= 15) {
            mech.add(40);
            add(a, Sev.WARN, "You didn't use any wind charges",
                "Wind charges are how you get height for a smash in the middle of a fight, and they also push you away from danger.",
                d("Wind charge jumps", 6, "Practice the wind-charge jump: jump, throw a charge at your feet, and steer your fall. Do 20 reps. Goal: land on a target 8 out of 10 times."));
        }
        if (r.hitsLanded >= 3) {
            if (r.swapHits == 0) {
                mech.add(40);
                add(a, Sev.WARN, "You never swapped weapons around your hits (attribute swapping)",
                    "Attribute swapping means switching weapons in the same moment you hit, so the hit uses the weapon you swapped to (for example a Breach mace to get through armor, or an axe to break a shield). Practice the swap so it happens on the hit, not before.",
                    d("Attribute swapping", 6, "Bind your two weapons to adjacent hotbar slots. On a zombie: hit with one, swap and hit with the other within 1 to 2 ticks. 30 reps. Goal: your next recording shows swap hits."));
            } else if (r.swapHits >= 2) {
                mech.add(90);
                add(a, Sev.GOOD, "You swapped weapons on " + r.swapHits + " hits",
                    "Good attribute swapping. Keep it consistent.", null);
            }
        }
        if (r.elytraTicks >= 40) add(a, Sev.INFO, "You glided for " + Math.round(r.elytraTicks / 20.0) + "s",
            "Gliding is a great way to gain height for a smash. Use fireworks to climb back up between dives.", null);
    }

    private static void packSpear(Recording r, Analysis a, List<Integer> mech) {
        if (r.spearHits >= 2) {
            double speed = r.spearSpeedSum / r.spearHits * 20.0;
            mech.add(clamp(speed / 5.5 * 100));
            if (speed < 3.5) add(a, Sev.WARN, "Your spear hits came at low speed (" + f1(speed) + " blocks/sec)",
                "A spear hits harder the faster you're moving into the target. Back up for a run-up, sprint in, and hit at full speed instead of standing and poking.",
                d("Charge hits", 6, "Back up 10 blocks from a mob, sprint straight at it and hit at top speed. 20 reps. Goal: average speed above 5 blocks/sec in your next recording."));
            else if (speed >= 5) add(a, Sev.GOOD, "Fast spear hits (" + f1(speed) + " blocks/sec)",
                "You're getting the speed bonus. Keep using run-ups.", null);
        } else if (r.seconds() >= 15) {
            mech.add(25);
            add(a, Sev.WARN, "You barely landed any spear hits",
                "Use the spear's longer reach: stay at the edge of range, move in fast and hit as you reach them.",
                d("Spear spacing", 6, "Duel a friend: you may only hit from the maximum distance you can reach. If you're closer, back off first. 10 rounds."));
        }
    }

    private static void packCrystal(Recording r, Analysis a, List<Integer> mech) {
        int crystals = r.used("End crystal");
        if (r.crystalDelayCount >= 3) {
            double avg = (double) r.crystalDelaySum / r.crystalDelayCount;
            mech.add(clamp(100 - (avg - 2) * 15));
            if (avg > 6) add(a, Sev.WARN, "Slow crystal timing (" + f1(avg) + " ticks between placing and hitting)",
                "Place the crystal and break it as fast as you can. Keep your crosshair on the spot, place with right click, then click once immediately. Waiting gives them time to move, heal or pop.",
                d("Crystal speed", 6, "In a creative world, place obsidian and spam place-then-break on the same spot for 3 minutes. Then repeat while a friend strafes. Goal: average under 4 ticks between place and break in your next recording."));
            else if (avg <= 3) add(a, Sev.GOOD, "Fast crystal timing (" + f1(avg) + " ticks)",
                "That's fast place-and-break speed.", null);
            else add(a, Sev.INFO, "Crystal timing is okay (" + f1(avg) + " ticks)",
                "Getting under 3 ticks gives them fewer chances to react.", null);
        }
        if (crystals >= 4 && r.crystalClicks < crystals / 2) {
            mech.add(40);
            add(a, Sev.WARN, "Many crystals you placed were never hit by you (" + r.crystalClicks + " of " + crystals + ")",
                "Only place a crystal when you can break it right away. Placing without breaking gives them free time to break it first or step out of range.",
                d("Place-break pairs", 4, "Practice strict pairs: place, break, place, break for 100 crystals. Don't place a second crystal until the first is gone. Goal: hits on crystals close to the number you placed."));
        }
        if (crystals == 0 && r.crystalClicks == 0 && r.seconds() >= 15) {
            add(a, Sev.INFO, "No crystals were used",
                "Crystal PvP is about placing obsidian and crystals and breaking them fast. If this was a different mode, use the Mode button to switch.", null);
        }
    }

    private static void packCart(Recording r, Analysis a, List<Integer> mech) {
        int carts = r.used("TNT minecart");
        if (carts == 0) {
            add(a, Sev.INFO, "No TNT minecarts were placed",
                "Cart PvP is about placing rails and TNT minecarts and detonating them when the enemy walks into the blast. If this was a different mode, use the Mode button to switch.", null);
            return;
        }
        if (r.hitsLanded == 0) {
            mech.add(30);
            add(a, Sev.WARN, "Your carts didn't land any damage",
                "Timing is everything: place the rail where they're heading, set the cart, and trigger it just as they step in range. Don't trigger early, and move out of the blast before it goes off.",
                d("Cart timing", 8, "Practice on a friend or mobs: lay a rail, place a cart and trigger it only when they're within about 2 blocks. 10 attempts. Goal: 5 land damage. Then do it while backing away with an ender pearl so you're clear of the blast."));
        } else if (r.hitsLanded >= carts * 0.5) {
            mech.add(85);
            add(a, Sev.GOOD, "Your carts landed (" + r.hitsLanded + " hits from " + carts + " carts)",
                "Good cart timing.", null);
        } else {
            mech.add(55);
            add(a, Sev.WARN, "Only some of your carts landed (" + r.hitsLanded + " hits from " + carts + " carts)",
                "Wait until they're committed to the path before you trigger the cart, and place the next one while the first is exploding.",
                d("Cart chains", 6, "Practice placing a second cart while the first one is still going off. 10 reps with a friend. Goal: a continuous chain with no gap for them to heal."));
        }
    }

    private static void packPot(Recording r, Analysis a, List<Integer> mech) {
        int splash = r.used("Splash potion");
        if (splash >= 3) {
            double down = (double) r.potsDown / Math.max(1, r.potsDown + r.potsAhead);
            mech.add(clamp(down * 100));
            if (down < 0.5) add(a, Sev.WARN, "Most potions were thrown without looking down (" + pct(down) + " at your feet)",
                "To heal yourself with a splash potion, look almost straight down so it lands on you. Throwing ahead can miss you completely while you keep running.",
                d("Potion aim", 5, "In a creative world with a friend hitting you: switch to a potion, look down, throw, and switch back while running. 20 reps. Goal: every heal potion lands on you."));
            else if (down >= 0.7) add(a, Sev.GOOD, "Good potion aim (" + pct(down) + " thrown at your feet)",
                "You're landing your splash potions on yourself.", null);
        } else if (r.seconds() >= 20) {
            add(a, Sev.INFO, "You threw few splash potions",
                "In pot PvP, healing and buff potions decide fights. Practice throwing them while you keep moving.", null);
        }
    }

    private static void packUhc(Recording r, Analysis a, List<Integer> mech) {
        double burnSecs = r.burnTicks / 20.0;
        int water = r.used("Water bucket"), lava = r.used("Lava bucket"), web = r.used("Cobweb");
        if (burnSecs >= 3 && water == 0) {
            mech.add(20);
            add(a, Sev.BAD, "You were on fire for " + Math.round(burnSecs) + "s without using water",
                "Always carry a water bucket. Place it at your feet to put the fire out and pick it back up. It also clears lava and cobwebs and can save you from a fall.",
                d("Water extinguish", 5, "In a creative-survival world: light yourself on fire, then switch to the bucket, place water at your feet and pick it up again. 15 reps. Goal: fire out in under 2 seconds."));
        } else if (burnSecs >= 3) {
            mech.add(75);
            add(a, Sev.GOOD, "You put the fire out with water", "Good use of a bucket.", null);
        }
        if (r.lavaTicks >= 20) {
            mech.add(25);
            add(a, Sev.WARN, "You stood in lava for " + f1(r.lavaTicks / 20.0) + "s",
                "Don't fight in your own lava. Place it where they will be, then step away and clear it with water before you move in.",
                d("Lava handling", 6, "Practice placing lava, backing off, and clearing it with water and picking it up again. 10 reps. Goal: no damage taken from your own lava."));
        }
        if (lava >= 1) {
            mech.add(80);
            add(a, Sev.GOOD, "You used lava " + lava + " time" + (lava > 1 ? "s" : ""),
                "Lava is strongest when they're pinned in a cobweb or boxed in. Place it under or next to them, then back away.", null);
        }
        if (lava == 0 && web == 0 && r.seconds() >= 30) {
            mech.add(40);
            add(a, r.hitsLanded < r.hitsTaken ? Sev.WARN : Sev.INFO, "You didn't use lava or cobwebs",
                "UHC fights are often won with utility. Cobwebs pin the enemy so you get free hits, and lava punishes anyone stuck in them.",
                d("Lava and web setups", 10, "In a creative world: (1) place a cobweb on a friend's path and hit them while they're stuck, (2) place lava beside them, then water to clear it, (3) pick the lava back up. 10 tries. Goal: 5 clean web hits without burning yourself."));
        }
        if (web >= 1) add(a, Sev.INFO, "You placed " + web + " cobweb" + (web > 1 ? "s" : ""),
            "Place webs where they'll step, not where they already are.", null);
        double webSecs = r.webTicks / 20.0;
        if (webSecs >= 2) {
            mech.add(30);
            add(a, Sev.WARN, "You were stuck in cobweb for " + f1(webSecs) + "s",
                "Break webs fast with your sword, or place a water bucket: water destroys cobwebs. Standing in a web gives them free hits.",
                d("Escaping webs", 4, "Have a friend web you in. Practice clearing it with the sword and with a water bucket. 15 reps. Goal: free in under 1.5 seconds."));
        }
        int gapsAndHeads = r.used("Golden apple") + r.used("Enchanted golden apple") + r.used("Golden head");
        if (gapsAndHeads == 0 && r.damageTaken / 2 >= 8) {
            mech.add(25);
            add(a, Sev.WARN, "You lost " + f1(r.damageTaken / 2) + " hearts and never ate a golden apple or head",
                "Gap timing is a big UHC skill. Eat in the gap between exchanges, not while they're hitting you, and before you're under 5 hearts.",
                d("Gap timing", 5, "Put your gapples on a hotbar slot you can reach without looking. Practice sprint-away, switch, eat, switch back 20 times. In real fights, eat after a trade when they're not in range."));
        } else if (gapsAndHeads >= 1) {
            mech.add(80);
        }
        if (r.used("Arrow") >= 1) add(a, Sev.INFO, "You shot " + r.used("Arrow") + " arrow" + (r.used("Arrow") > 1 ? "s" : ""),
            "Bow shots are best at the start of a fight and while they're moving toward you.", null);
    }

    private static void packSmp(Recording r, Analysis a, List<Integer> mech) {
        if (!r.health.isEmpty() && r.health.get(0) < 14f) {
            mech.add(30);
            add(a, Sev.WARN, "You started the fight below 7 hearts",
                "Heal up before you engage. Starting at low health means one mistake kills you, and the enemy knows it.",
                d("Pick your fights", 4, "Make a rule: never start or accept a fight under 16 health. If you're low, back off, eat a golden apple, and re-check. Do this for your next 5 fights."));
        } else if (!r.health.isEmpty()) {
            mech.add(75);
        }
        if (r.used("Totem pop") == 0 && r.died) add(a, Sev.INFO, "No totem was used before you died",
            "Keep a totem in your offhand in any fight you can't afford to lose.", null);
    }
}
