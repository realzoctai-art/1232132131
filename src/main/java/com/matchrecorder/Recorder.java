package com.matchrecorder;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.text.SimpleDateFormat;
import java.util.*;

/**
 * Samples the match every client tick while recording and stores the numbers.
 * Everything is measured from what your own client can see (your health, other players' hurt
 * animations, your clicks, your inventory), so results are close estimates, not server-side truth.
 */
public final class Recorder {
    private static final Item[] ITEMS = {
        Items.GOLDEN_APPLE, Items.ENCHANTED_GOLDEN_APPLE, Items.POTION,
        Items.SPLASH_POTION, Items.ENDER_PEARL, Items.TOTEM_OF_UNDYING
    };
    private static final String[] NAMES = {
        "Golden apple", "Enchanted golden apple", "Potion", "Splash potion", "Ender pearl", "Totem pop"
    };
    private static final int TOTEM = 5;

    private static Recording rec;
    private static int ticks, lastClickTick, lastDamageTick, lastUseHeld, lastUsing, combo, takenStreak, lastMyHurt;
    private static float lastHp;
    private static boolean attackWas, clickCrit, clickSprint;
    private static int[] prevCounts = new int[ITEMS.length];
    private static final Deque<Integer> clicks = new ArrayDeque<>();
    private static final Map<UUID, Integer> lastHurt = new HashMap<>();
    private static final Map<UUID, Integer> lastLanded = new HashMap<>();
    private static final Set<UUID> deadSeen = new HashSet<>();
    private static final Map<String, Integer> interactions = new HashMap<>();

    private Recorder() {}

    public static boolean isRecording() { return rec != null; }

    public static void toggle(Minecraft mc) {
        if (rec == null) start(mc); else stop(mc);
    }

    private static void start(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null) return;
        rec = new Recording();
        rec.startedAt = System.currentTimeMillis();
        rec.id = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date(rec.startedAt));
        ServerData sd = mc.getCurrentServer();
        rec.server = sd != null ? sd.ip : "Local world";

        ticks = 0; lastClickTick = -1000; lastDamageTick = -1000; lastUseHeld = -1000; lastUsing = -1000;
        combo = 0; takenStreak = 0; lastMyHurt = p.hurtTime; attackWas = false;
        lastHp = p.getHealth() + p.getAbsorptionAmount();
        clicks.clear(); lastHurt.clear(); lastLanded.clear(); deadSeen.clear(); interactions.clear();
        prevCounts = countItems(p);

        say(mc, "Recording started. Press " + Config.keyName(Config.get().toggleKey) + " again to stop.", ChatFormatting.RED);
    }

    public static void stop(Minecraft mc) {
        if (rec == null) return;
        Recording r = rec;
        rec = null;
        r.ticks = ticks;
        r.opponent = interactions.entrySet().stream()
            .max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("");
        if (r.ticks < Config.get().minSeconds * 20) {
            say(mc, "Recording was too short, so it was discarded.", ChatFormatting.YELLOW);
            return;
        }
        RecordingStore.save(r);
        say(mc, "Saved (" + Recording.fmt(r.ticks / 20) + "). Press " + Config.keyName(Config.get().menuKey)
            + " to see your analysis.", ChatFormatting.GREEN);
    }

    public static void tick(Minecraft mc) {
        if (rec == null) return;
        LocalPlayer p = mc.player;
        ClientLevel level = mc.level;
        if (p == null || level == null) { stop(mc); return; }
        Recording r = rec;

        if (p.isDeadOrDying() || mc.screen instanceof DeathScreen) {
            r.died = true;
            event("death", "You died");
            stop(mc);
            return;
        }

        ticks++;

        // --- health ---
        float hp = p.getHealth() + p.getAbsorptionAmount();
        if (ticks % 20 == 1) r.health.add(hp);
        if (hp < lastHp) { r.damageTaken += lastHp - hp; lastDamageTick = ticks; }
        lastHp = hp;
        if (p.getHealth() <= 6f) r.lowHealthTicks++;

        // --- input ---
        boolean attack = mc.options.keyAttack.isDown();
        boolean clicked = attack && !attackWas;
        attackWas = attack;
        if (mc.options.keyUse.isDown()) lastUseHeld = ticks;
        if (p.isUsingItem()) lastUsing = ticks;

        // --- nearest enemy ---
        AbstractClientPlayer nearest = null;
        float nd = 999f;
        for (AbstractClientPlayer o : level.players()) {
            if (o == p || o.isSpectator() || o.isDeadOrDying()) continue;
            float d = p.distanceTo(o);
            if (d < nd) { nd = d; nearest = o; }
        }

        boolean inCombat = nearest != null && nd < 8f;
        if (inCombat) {
            r.combatTicks++;
            if (p.getDeltaMovement().horizontalDistanceSqr() < 0.002) r.stillCombatTicks++;
        }

        // --- my swings ---
        if (clicked && inCombat && nd < 7f) {
            r.combatSwings++;
            r.combatClicks++;
            lastClickTick = ticks;
            clickCrit = !p.onGround() && p.fallDistance > 0 && !p.onClimbable() && !p.isInWater() && !p.isPassenger();
            clickSprint = p.isSprinting();
            clicks.addLast(ticks);
        }
        while (!clicks.isEmpty() && clicks.peekFirst() <= ticks - 20) clicks.pollFirst();
        r.peakCps = Math.max(r.peakCps, clicks.size());

        // --- hits I landed + kills ---
        for (AbstractClientPlayer o : level.players()) {
            if (o == p) continue;
            UUID id = o.getUUID();
            int prev = lastHurt.getOrDefault(id, 0);
            int cur = o.hurtTime;
            lastHurt.put(id, cur);
            float d = p.distanceTo(o);

            if (cur > prev && cur >= 8 && d < 8f && !o.isSpectator() && ticks - lastClickTick <= 8) {
                lastClickTick = -1000; // one click = one hit
                r.hitsLanded++;
                combo++;
                takenStreak = 0;
                r.maxCombo = Math.max(r.maxCombo, combo);
                r.hitDistanceSum += d;
                if (clickCrit) r.crits++;
                if (clickSprint) r.sprintHits++;
                lastLanded.put(id, ticks);
                interactions.merge(o.getName().getString(), 1, Integer::sum);
                if (r.hitsLanded + r.hitsTaken == 1) event("hit", "First hit landed");
                if (combo == 5) event("combo", "5-hit combo");
            }

            if (o.isDeadOrDying() && deadSeen.add(id)) {
                Integer lt = lastLanded.get(id);
                if (lt != null && ticks - lt < 80) {
                    r.kills++;
                    event("kill", "Killed " + o.getName().getString());
                }
            }
        }

        // --- hits I took ---
        int myHurt = p.hurtTime;
        if (myHurt > lastMyHurt && myHurt >= 8 && nearest != null && nd < 8f) {
            r.hitsTaken++;
            combo = 0;
            takenStreak++;
            r.maxTakenStreak = Math.max(r.maxTakenStreak, takenStreak);
            lastDamageTick = ticks;
            interactions.merge(nearest.getName().getString(), 1, Integer::sum);
            if (r.hitsLanded + r.hitsTaken == 1) event("hurt", "First hit taken");
            if (takenStreak == 4) event("hurt", "Got comboed (4 hits in a row)");
        }
        lastMyHurt = myHurt;

        // --- consumables ---
        int[] now = countItems(p);
        for (int k = 0; k < ITEMS.length; k++) {
            if (now[k] < prevCounts[k]) {
                boolean used = (k == TOTEM)
                    ? ticks - lastDamageTick <= 5
                    : (ticks - lastUseHeld <= 3 || ticks - lastUsing <= 3);
                if (used) {
                    r.used.merge(NAMES[k], prevCounts[k] - now[k], Integer::sum);
                    event("item", NAMES[k] + " at " + String.format(Locale.ROOT, "%.1f", p.getHealth() / 2f) + " hearts");
                }
            }
        }
        prevCounts = now;

        // --- on-screen indicator ---
        if (ticks % 20 == 0) {
            mc.gui.setOverlayMessage(Component.literal("REC  " + Recording.fmt(ticks / 20)).withStyle(ChatFormatting.RED, ChatFormatting.BOLD), false);
        }
    }

    private static int[] countItems(LocalPlayer p) {
        int[] c = new int[ITEMS.length];
        Inventory inv = p.getInventory();
        for (int i = 0; i < 36; i++) add(c, inv.getItem(i));
        add(c, p.getOffhandItem());
        return c;
    }

    private static void add(int[] c, ItemStack s) {
        if (s.isEmpty()) return;
        for (int k = 0; k < ITEMS.length; k++) if (s.is(ITEMS[k])) c[k] += s.getCount();
    }

    private static void event(String kind, String text) {
        if (rec != null && rec.events.size() < 300) rec.events.add(new Recording.Event(ticks, kind, text));
    }

    private static void say(Minecraft mc, String msg, ChatFormatting color) {
        mc.gui.getChat().addMessage(
            Component.literal("[Match Recorder] ").withStyle(ChatFormatting.DARK_GRAY)
                .append(Component.literal(msg).withStyle(color)));
    }
}
