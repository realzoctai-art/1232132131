package com.matchrecorder;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;

import java.text.SimpleDateFormat;
import java.util.*;

/**
 * Samples the match every client tick while recording and stores the numbers.
 * Everything is measured from what your own client can see (your health, other players' hurt
 * animations, your clicks, your inventory), so results are close estimates, not server-side truth.
 */
public final class Recorder {
    private static final Item[] ITEMS = {
        Items.GOLDEN_APPLE, Items.ENCHANTED_GOLDEN_APPLE, Items.POTION, Items.SPLASH_POTION, Items.ENDER_PEARL,
        Items.TOTEM_OF_UNDYING, Items.END_CRYSTAL, Items.OBSIDIAN, Items.COBWEB, Items.LAVA_BUCKET,
        Items.WATER_BUCKET, Items.TNT_MINECART, Items.RAIL, Items.ACTIVATOR_RAIL, Items.WIND_CHARGE,
        Items.FIREWORK_ROCKET, Items.ARROW, Items.PLAYER_HEAD
    };
    private static final String[] NAMES = {
        "Golden apple", "Enchanted golden apple", "Potion", "Splash potion", "Ender pearl",
        "Totem pop", "End crystal", "Obsidian", "Cobweb", "Lava bucket",
        "Water bucket", "TNT minecart", "Rail", "Activator rail", "Wind charge",
        "Firework", "Arrow", "Golden head"
    };
    private static final int GAPPLE = 0, GOD = 1, POTION = 2, SPLASH = 3, TOTEM = 5, CRYSTAL = 6, HEAD = 17;
    private static final Set<Integer> HEAL_ITEMS = Set.of(GAPPLE, GOD, POTION, SPLASH, HEAD);
    private static final Set<Integer> EVENT_ITEMS = Set.of(0, 1, 2, 3, 4, 5, 8, 9, 10, 11, 14, 17);

    private static Recording rec;
    private static int ticks, lastClickTick, lastDamageTick, lastUseHeld, lastUsing, combo, takenStreak, lastMyHurt;
    private static int lastWeaponChange, lastMyShieldBreak, lastMyBroken, lastCrystalPlace, prevBlocks;
    private static float lastHp;
    private static boolean attackWas, useWas, prevBlocking, clickCrit, clickSprint, clickSwapped;
    private static double clickFall, clickSpeed;
    private static String lastWeapon = "hand", clickWeapon = "hand";
    private static int[] prevCounts = new int[ITEMS.length];
    private static final Deque<Integer> clicks = new ArrayDeque<>();
    private static final Map<UUID, Integer> lastHurt = new HashMap<>();
    private static final Map<UUID, Integer> lastLanded = new HashMap<>();
    private static final Map<UUID, Integer> pendingBreak = new HashMap<>();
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
        rec.armor = armorOf(p);
        rec.hint = hint(mc);

        ticks = 0; lastClickTick = -1000; lastDamageTick = -1000; lastUseHeld = -1000; lastUsing = -1000;
        lastMyShieldBreak = -1000; lastMyBroken = -1000; lastCrystalPlace = -1000;
        combo = 0; takenStreak = 0; lastMyHurt = p.hurtTime; attackWas = false; useWas = false; prevBlocking = false;
        lastWeapon = weaponKey(p.getMainHandItem()); lastWeaponChange = -1000; clickWeapon = lastWeapon;
        lastHp = p.getHealth() + p.getAbsorptionAmount();
        clicks.clear(); lastHurt.clear(); lastLanded.clear(); pendingBreak.clear(); deadSeen.clear(); interactions.clear();
        prevCounts = countItems(p);
        prevBlocks = blockCount(p);

        say(mc, "Recording started. Press " + Config.keyName(Config.get().toggleKey) + " again to stop.", ChatFormatting.RED);
    }

    public static void stop(Minecraft mc) {
        if (rec == null) return;
        Recording r = rec;
        rec = null;
        r.ticks = ticks;
        r.hint = (r.hint + " " + hint(mc)).trim();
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

        // --- environment (lava, fire, webs, elytra) ---
        if (p.isOnFire()) r.burnTicks++;
        if (p.isInLava()) r.lavaTicks++;
        if (p.isFallFlying()) r.elytraTicks++;
        if (level.getBlockState(p.blockPosition()).is(Blocks.COBWEB)) r.webTicks++;

        // --- input ---
        boolean attack = mc.options.keyAttack.isDown();
        boolean clicked = attack && !attackWas;
        attackWas = attack;
        boolean use = mc.options.keyUse.isDown();
        boolean useClicked = use && !useWas;
        useWas = use;
        if (use) lastUseHeld = ticks;
        if (p.isUsingItem()) lastUsing = ticks;

        String weapon = weaponKey(p.getMainHandItem());
        if (!weapon.equals(lastWeapon)) { lastWeapon = weapon; lastWeaponChange = ticks; }
        if (useClicked && weapon.equals("rod")) r.rodCasts++;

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
            r.holdTicks.merge(weapon, 1, Integer::sum);
            if (p.isBlocking()) r.shieldTicks++;
        }

        // --- my shield getting disabled (stunned) ---
        boolean blockingNow = p.isBlocking();
        if (prevBlocking && !blockingNow && use && !p.isUsingItem()) {
            r.myShieldBroken++;
            lastMyBroken = ticks;
            event("shield", "Your shield was disabled");
        }
        prevBlocking = blockingNow;

        // --- my clicks: crystals first, then melee ---
        if (clicked && mc.hitResult instanceof EntityHitResult ehr && ehr.getEntity() instanceof EndCrystal) {
            r.crystalClicks++;
            int delay = ticks - lastCrystalPlace;
            if (delay >= 0 && delay <= 30) { r.crystalDelaySum += delay; r.crystalDelayCount++; }
            lastClickTick = ticks;
            clickWeapon = "crystal"; clickCrit = false; clickSprint = false; clickSwapped = false;
            clickFall = 0; clickSpeed = 0;
        } else if (clicked && inCombat && nd < 7f) {
            r.combatSwings++;
            r.combatClicks++;
            lastClickTick = ticks;
            clickWeapon = weapon;
            clickCrit = !p.onGround() && p.fallDistance > 0 && !p.onClimbable() && !p.isInWater() && !p.isPassenger();
            clickSprint = p.isSprinting();
            clickFall = p.fallDistance;
            clickSwapped = ticks - lastWeaponChange <= 4;
            clickSpeed = p.getDeltaMovement().horizontalDistance();
            clicks.addLast(ticks);
            if (nearest.isBlocking()) {
                if (weapon.equals("axe")) { r.shieldClicks++; pendingBreak.put(nearest.getUUID(), ticks); }
                else r.swingsIntoShield++;
            }
        }
        while (!clicks.isEmpty() && clicks.peekFirst() <= ticks - 20) clicks.pollFirst();
        r.peakCps = Math.max(r.peakCps, clicks.size());

        // --- did an axe swing disable their shield? (estimated: they stopped blocking right after) ---
        Iterator<Map.Entry<UUID, Integer>> it = pendingBreak.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Integer> e = it.next();
            int dt = ticks - e.getValue();
            Player o = level.getPlayerByUUID(e.getKey());
            if (dt >= 1 && dt <= 6 && o != null && !o.isBlocking() && !o.isUsingItem()) {
                r.shieldBreaks++;
                lastMyShieldBreak = ticks;
                event("shield", "Shield broken");
                it.remove();
            } else if (dt > 6) {
                it.remove();
            }
        }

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
                if (r.hitTicks.size() < 1000) r.hitTicks.add(ticks);
                interactions.merge(o.getName().getString(), 1, Integer::sum);

                r.hitsByWeapon.merge(clickWeapon, 1, Integer::sum);
                if (clickSwapped) r.swapHits++;
                if (clickWeapon.equals("mace")) {
                    r.maceHits++;
                    if (clickFall > 1.5) {
                        r.maceSmashes++;
                        r.maceMaxFall = Math.max(r.maceMaxFall, clickFall);
                        event("hit", "Mace smash (fell " + String.format(Locale.ROOT, "%.1f", clickFall) + " blocks)");
                    }
                }
                if (clickWeapon.equals("spear")) { r.spearHits++; r.spearSpeedSum += clickSpeed; }
                if (ticks - lastMyShieldBreak <= 100) {
                    r.stunFollowups++;
                    if (clickWeapon.equals("mace")) { r.stunSlams++; event("stun", "Stun slam"); }
                }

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
            if (r.takenTicks.size() < 1000) r.takenTicks.add(ticks);
            if (ticks - lastMyBroken <= 100) r.stunnedHits++;
            interactions.merge(nearest.getName().getString(), 1, Integer::sum);
            if (r.hitsLanded + r.hitsTaken == 1) event("hurt", "First hit taken");
            if (takenStreak == 4) event("hurt", "Got comboed (4 hits in a row)");
        }
        lastMyHurt = myHurt;

        // --- consumables, utility items and placed blocks ---
        int[] now = countItems(p);
        for (int k = 0; k < ITEMS.length; k++) {
            if (now[k] < prevCounts[k]) {
                boolean usedIt = (k == TOTEM)
                    ? ticks - lastDamageTick <= 5
                    : (ticks - lastUseHeld <= 3 || ticks - lastUsing <= 3);
                if (usedIt) {
                    r.used.merge(NAMES[k], prevCounts[k] - now[k], Integer::sum);
                    float hpNow = p.getHealth();
                    if (k == CRYSTAL) lastCrystalPlace = ticks;
                    if (HEAL_ITEMS.contains(k)) {
                        if (hpNow <= 6f) r.lateHeals++;
                        else if (hpNow >= 16f) r.earlyHeals++;
                    }
                    if (k == SPLASH) {
                        if (p.getXRot() > 60f) r.potsDown++; else r.potsAhead++;
                    }
                    if (EVENT_ITEMS.contains(k)) {
                        event("item", NAMES[k] + " at " + String.format(Locale.ROOT, "%.1f", hpNow / 2f) + " hearts");
                    }
                }
            }
        }
        prevCounts = now;

        int blocks = blockCount(p);
        if (blocks < prevBlocks && ticks - lastUseHeld <= 3) r.blocksPlaced += prevBlocks - blocks;
        prevBlocks = blocks;

        // --- on-screen indicator ---
        if (ticks % 20 == 0) {
            mc.gui.setOverlayMessage(Component.literal("REC  " + Recording.fmt(ticks / 20)).withStyle(ChatFormatting.RED, ChatFormatting.BOLD), false);
        }
    }

    // ------------------------------------------------------------------ helpers

    private static String weaponKey(ItemStack s) {
        if (s.isEmpty()) return "hand";
        String path = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        if (path.equals("mace")) return "mace";
        if (path.endsWith("_sword")) return "sword";
        if (path.endsWith("_axe")) return "axe";
        if (path.endsWith("_spear")) return "spear";
        if (path.equals("bow") || path.equals("crossbow") || path.equals("trident") || path.equals("shield")) return path;
        if (path.equals("fishing_rod")) return "rod";
        if (path.equals("end_crystal")) return "crystal";
        return "other";
    }

    private static String armorOf(LocalPlayer p) {
        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.isEmpty()) return "none";
        String path = BuiltInRegistries.ITEM.getKey(chest.getItem()).getPath();
        if (path.startsWith("netherite")) return "netherite";
        if (path.startsWith("diamond")) return "diamond";
        if (path.startsWith("iron")) return "iron";
        return "other";
    }

    /** Server address plus the sidebar scoreboard title, lower-cased, used as a hint for mode detection. */
    private static String hint(Minecraft mc) {
        StringBuilder sb = new StringBuilder();
        try {
            ServerData sd = mc.getCurrentServer();
            if (sd != null) sb.append(sd.ip).append(' ').append(sd.name);
            if (mc.level != null) {
                Objective o = mc.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
                if (o != null) sb.append(' ').append(o.getDisplayName().getString());
            }
        } catch (Exception ignored) {}
        return sb.toString().toLowerCase(Locale.ROOT);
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

    private static int blockCount(LocalPlayer p) {
        int c = 0;
        Inventory inv = p.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && s.getItem() instanceof BlockItem) c += s.getCount();
        }
        ItemStack off = p.getOffhandItem();
        if (!off.isEmpty() && off.getItem() instanceof BlockItem) c += off.getCount();
        return c;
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
