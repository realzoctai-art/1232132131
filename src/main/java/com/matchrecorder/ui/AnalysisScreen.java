package com.matchrecorder.ui;

import com.matchrecorder.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Scrollable analysis of one match: grade, scores, key stats, health graph, mistakes and tips. */
public class AnalysisScreen extends Screen {
    private static final int TOP = 46;

    private final Screen parent;
    private final Recording r;
    private Analysis a;
    private double scroll;
    private int contentH;

    public AnalysisScreen(Screen parent, Recording r, Analysis a) {
        super(Component.literal("Match Analysis"));
        this.parent = parent;
        this.r = r;
        this.a = a;
    }

    private int panelW() { return Math.min(width - 32, 440); }
    private int left() { return (width - panelW()) / 2; }

    @Override
    protected void init() {
        addRenderableWidget(Ui.pill(font, left(), 12, 56, 22, "< Back", b -> onClose()));
        addRenderableWidget(new Ui.Flat(left() + panelW() - 160, 12, 160, 22, (g, px, py, pw, ph, hov) -> {
            Ui.box(g, px, py, pw, ph, hov ? Ui.PANEL_HOVER : Ui.PANEL, hov ? Ui.ACCENT : Ui.BORDER);
            String s = (a.auto ? "Auto: " : "Mode: ") + a.mode.label;
            Ui.text(g, font, s, px + (pw - font.width(s)) / 2, py + (ph - font.lineHeight) / 2 + 1, Ui.TEXT);
        }, b -> {
            r.modeOverride = Mode.nextOverride(r.modeOverride);
            RecordingStore.save(r);
            a = Analyzer.analyze(r);
            scroll = 0;
        }));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, Ui.BG);
        int x = left(), w = panelW();

        String who = r.opponent.isEmpty() ? "Match analysis" : "Match vs " + r.opponent;
        Ui.text(g, font, Ui.bold(who), x + 64, 13, Ui.TEXT);
        Ui.text(g, font, Recording.fmt(r.ticks / 20) + "  |  " + r.server, x + 64, 25, Ui.MUTED);

        int viewBottom = height - 10;
        g.enableScissor(0, TOP, width, viewBottom);
        int endY = drawContent(g, x, TOP - (int) scroll, w);
        g.disableScissor();

        contentH = endY + (int) scroll - TOP;
        int viewH = viewBottom - TOP;
        double max = Math.max(0, contentH - viewH);
        if (scroll > max) scroll = max;
        if (max > 0) {
            int trackX = x + w + 6;
            int barH = Math.max(24, (int) ((double) viewH * viewH / contentH));
            int barY = TOP + (int) ((viewH - barH) * (scroll / max));
            g.fill(trackX, barY, trackX + 3, barY + barH, Ui.BORDER);
        }
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int viewH = height - 10 - TOP;
        double max = Math.max(0, contentH - viewH);
        scroll = Math.max(0, Math.min(max, scroll - scrollY * 24));
        return true;
    }

    // ------------------------------------------------------------------ content

    private int drawContent(GuiGraphics g, int x, int y, int w) {
        // ---- summary card: grade + 4 score bars ----
        Ui.box(g, x, y, w, 86, Ui.PANEL, Ui.BORDER);
        int gc = Ui.gradeColor(a.grade);
        Ui.box(g, x + 10, y + 11, 64, 64, 0xFF11151B, gc);
        Ui.bigText(g, font, a.grade, x + 42, y + 33, 3f, gc);
        String sc = a.score + " / 100";
        Ui.text(g, font, sc, x + 42 - font.width(sc) / 2, y + 60, Ui.MUTED);

        int row = y + 11;
        int barX = x + 90 + 84;
        int barW = Math.max(40, w - 90 - 84 - 42);
        for (Map.Entry<String, Integer> e : a.scores.entrySet()) {
            Ui.text(g, font, e.getKey(), x + 90, row, Ui.MUTED);
            g.fill(barX, row + 2, barX + barW, row + 8, Ui.BORDER);
            int v = e.getValue();
            g.fill(barX, row + 2, barX + (int) (barW * v / 100.0), row + 8, Ui.scoreColor(v));
            Ui.text(g, font, String.valueOf(v), x + w - 30, row, Ui.TEXT);
            row += 17;
        }
        y += 86 + 10;

        // ---- detected mode ----
        String why = a.auto ? "Detected from: " + String.join(", ", a.modeReasons) + ". " : "";
        y = card(g, x, y, w, Ui.ACCENT,
            "Mode: " + a.mode.label + (a.auto ? " (auto-detected)" : " (picked by you)"),
            why + "Coaching on: " + a.mode.covers + ". Wrong mode? Click the button at the top right to change it.", null);
        y += 4;

        // ---- focus card ----
        Analysis.Insight top = null;
        for (Analysis.Insight i : a.insights) {
            if (i.sev() == Analysis.Sev.BAD || i.sev() == Analysis.Sev.WARN) { top = i; break; }
        }
        Ui.text(g, font, Ui.bold("FOCUS ON THIS NEXT"), x, y, Ui.MUTED);
        y += 13;
        if (top != null) {
            y = card(g, x, y, w, top.sev() == Analysis.Sev.BAD ? Ui.BAD : Ui.WARN, top.title(), top.tip(), top.drill());
        } else {
            y = card(g, x, y, w, Ui.GOOD, "Clean match", "Nothing major to fix here. Keep doing what you're doing.", null);
        }
        y += 6;

        // ---- stat chips ----
        int cw = (w - 16) / 3;
        String[][] chips = chips();
        for (int i = 0; i < chips.length; i++) {
            int cx = x + (i % 3) * (cw + 8);
            int cy = y + (i / 3) * 44;
            Ui.box(g, cx, cy, cw, 38, Ui.PANEL, Ui.BORDER);
            Ui.text(g, font, Ui.bold(chips[i][0]), cx + 8, cy + 7, Ui.TEXT);
            String label = chips[i][1];
            if (font.width(label) > cw - 12) label = font.plainSubstrByWidth(label, cw - 12);
            Ui.text(g, font, label, cx + 8, cy + 22, Ui.MUTED);
        }
        y += 88 + 6;

        // ---- health graph ----
        y = drawHealth(g, x, y, w);

        // ---- insights ----
        y = section(g, x, y, w, "NEEDS WORK", Analysis.Sev.BAD, Analysis.Sev.WARN);
        y = plan(g, x, y, w);
        y = section(g, x, y, w, "GOING WELL", Analysis.Sev.GOOD, null);
        y = section(g, x, y, w, "DETAILS", Analysis.Sev.INFO, null);

        // ---- key moments ----
        if (!r.events.isEmpty()) {
            Ui.text(g, font, Ui.bold("KEY MOMENTS"), x, y, Ui.MUTED);
            y += 13;
            int shown = Math.min(r.events.size(), 14);
            Ui.box(g, x, y, w, shown * 13 + 12 + (r.events.size() > shown ? 13 : 0), Ui.PANEL, Ui.BORDER);
            int ey = y + 7;
            for (int i = 0; i < shown; i++) {
                Recording.Event ev = r.events.get(i);
                Ui.text(g, font, Recording.fmt(ev.t / 20), x + 10, ey, Ui.ACCENT);
                int col = switch (ev.kind) {
                    case "death", "hurt" -> Ui.BAD;
                    case "kill", "combo" -> Ui.GOOD;
                    default -> Ui.TEXT;
                };
                Ui.text(g, font, ev.text, x + 50, ey, col);
                ey += 13;
            }
            if (r.events.size() > shown) Ui.text(g, font, "+" + (r.events.size() - shown) + " more", x + 50, ey, Ui.MUTED);
            y += shown * 13 + 12 + (r.events.size() > shown ? 13 : 0) + 10;
        }
        return y + 4;
    }

    private String[][] chips() {
        String hits = r.hitsLanded + " - " + r.hitsTaken;
        String hearts = String.format(Locale.ROOT, "%.1f", r.damageTaken / 2.0);
        String accP = Math.round(r.accuracy() * 100) + "%";
        String[] H = {hits, "Hits landed / taken"};
        String[] L = {hearts, "Hearts lost"};
        String[] ACC = {accP, "Swing accuracy"};
        String[] COMBO = {String.valueOf(r.maxCombo), "Best combo"};
        String[] CRIT = {Math.round(r.critRate() * 100) + "%", "Crit rate"};
        String[] CPS = {String.format(Locale.ROOT, "%.1f", r.avgCps()), "Avg clicks / sec in fights"};
        String[] PEARL = {String.valueOf(r.used("Ender pearl")), "Ender pearls"};
        String[] TOTEM = {String.valueOf(r.used("Totem pop")), "Totem pops"};
        int heals = r.heals();
        String[] HEAL = {String.valueOf(heals), "Healing items used"};
        switch (a.mode) {
            case CRYSTAL: {
                String delay = r.crystalDelayCount > 0
                    ? String.format(Locale.ROOT, "%.1f", (double) r.crystalDelaySum / r.crystalDelayCount) : "-";
                return new String[][] {H, {String.valueOf(r.used("End crystal")), "Crystals placed"},
                    {delay, "Ticks place to hit"}, TOTEM, PEARL, L};
            }
            case CART:
                return new String[][] {H, {String.valueOf(r.used("TNT minecart")), "Carts placed"},
                    {String.valueOf(r.used("Rail") + r.used("Activator rail")), "Rails placed"}, TOTEM, PEARL, L};
            case MACE:
                return new String[][] {H, {r.maceSmashes + " / " + r.maceHits, "Smash hits"},
                    {String.format(Locale.ROOT, "%.1f", r.maceMaxFall), "Best fall (blocks)"},
                    {String.valueOf(r.swapHits), "Swap hits"}, {String.valueOf(r.stunSlams), "Stun slams"}, L};
            case SPEAR: {
                String sp = r.spearHits > 0 ? String.format(Locale.ROOT, "%.1f", r.spearSpeedSum / r.spearHits * 20.0) : "-";
                return new String[][] {H, {String.valueOf(r.spearHits), "Spear hits"}, {sp, "Avg hit speed (blocks/s)"}, ACC, COMBO, L};
            }
            case AXE:
                return new String[][] {H, ACC, {r.shieldBreaks + " / " + r.shieldClicks, "Shield breaks"},
                    {String.valueOf(r.stunFollowups), "Stun follow-ups"}, CPS, L};
            case POT: {
                int thrown = r.potsDown + r.potsAhead;
                String down = thrown > 0 ? Math.round(100.0 * r.potsDown / thrown) + "%" : "-";
                return new String[][] {H, {String.valueOf(r.used("Splash potion")), "Splash potions"},
                    {down, "Thrown at feet"}, HEAL, PEARL, L};
            }
            case UHC:
                return new String[][] {H, ACC, {r.used("Lava bucket") + " / " + r.used("Cobweb"), "Lava / webs placed"},
                    {String.format(Locale.ROOT, "%.0fs", r.burnTicks / 20.0), "Time on fire"}, HEAL, L};
            case SMP:
                return new String[][] {H, ACC, HEAL, TOTEM, PEARL, L};
            default:
                return new String[][] {H, ACC, COMBO, CRIT, CPS, L};
        }
    }

    private int section(GuiGraphics g, int x, int y, int w, String title, Analysis.Sev s1, Analysis.Sev s2) {
        boolean any = false;
        for (Analysis.Insight i : a.insights) if (i.sev() == s1 || i.sev() == s2) { any = true; break; }
        if (!any) return y;
        Ui.text(g, font, Ui.bold(title), x, y, Ui.MUTED);
        y += 13;
        for (Analysis.Insight i : a.insights) {
            if (i.sev() != s1 && i.sev() != s2) continue;
            int color = switch (i.sev()) {
                case BAD -> Ui.BAD;
                case WARN -> Ui.WARN;
                case GOOD -> Ui.GOOD;
                default -> Ui.ACCENT;
            };
            y = card(g, x, y, w, color, i.title(), i.tip(), i.drill());
        }
        return y + 6;
    }

    /** Draws one titled card with wrapped text (and an optional practice drill); returns the y below it. */
    private int card(GuiGraphics g, int x, int y, int w, int color, String title, String tip, Analysis.Drill drill) {
        List<FormattedCharSequence> titleLines = Ui.wrap(font, title, w - 26);
        List<FormattedCharSequence> tipLines = Ui.wrap(font, tip, w - 26);
        List<FormattedCharSequence> drillLines = drill == null ? List.of() : Ui.wrap(font, drill.text(), w - 26);
        int h = 10 + titleLines.size() * 11 + 3 + tipLines.size() * 10 + 8
            + (drill == null ? 0 : 6 + 12 + drillLines.size() * 10);
        Ui.box(g, x, y, w, h, Ui.PANEL, Ui.BORDER);
        g.fill(x + 1, y + 1, x + 4, y + h - 1, color);
        int ty = y + 8;
        for (FormattedCharSequence l : titleLines) { g.drawString(font, l, x + 14, ty, Ui.TEXT); ty += 11; }
        ty += 3;
        for (FormattedCharSequence l : tipLines) { g.drawString(font, l, x + 14, ty, Ui.MUTED); ty += 10; }
        if (drill != null) {
            ty += 6;
            Ui.text(g, font, Ui.bold("HOW TO PRACTICE: " + drill.topic() + " (~" + drill.minutes() + " min)"), x + 14, ty, Ui.ACCENT);
            ty += 12;
            for (FormattedCharSequence l : drillLines) { g.drawString(font, l, x + 14, ty, 0xFFC5CEDD); ty += 10; }
        }
        return y + h + 6;
    }

    /** Short numbered practice plan built from the top mistakes. */
    private int plan(GuiGraphics g, int x, int y, int w) {
        List<Analysis.Drill> ds = new java.util.ArrayList<>();
        for (Analysis.Insight i : a.insights) {
            if ((i.sev() == Analysis.Sev.BAD || i.sev() == Analysis.Sev.WARN) && i.drill() != null && ds.size() < 3) ds.add(i.drill());
        }
        if (ds.isEmpty()) return y;
        int total = 0;
        for (Analysis.Drill d : ds) total += d.minutes();
        List<FormattedCharSequence> foot = Ui.wrap(font,
            "About " + total + " minutes. Then record your next match and check whether these numbers improved.", w - 26);
        int h = 10 + ds.size() * 14 + 4 + foot.size() * 10 + 6;
        Ui.text(g, font, Ui.bold("COACH'S PRACTICE PLAN"), x, y, Ui.MUTED);
        y += 13;
        Ui.box(g, x, y, w, h, Ui.PANEL, Ui.BORDER);
        g.fill(x + 1, y + 1, x + 4, y + h - 1, Ui.ACCENT);
        int ty = y + 8;
        for (int i = 0; i < ds.size(); i++) {
            Analysis.Drill d = ds.get(i);
            Ui.text(g, font, Ui.bold((i + 1) + "."), x + 14, ty, Ui.ACCENT);
            Ui.text(g, font, d.topic(), x + 30, ty, Ui.TEXT);
            String m = d.minutes() + " min";
            Ui.text(g, font, m, x + w - 12 - font.width(m), ty, Ui.MUTED);
            ty += 14;
        }
        ty += 4;
        for (FormattedCharSequence l : foot) { g.drawString(font, l, x + 14, ty, Ui.MUTED); ty += 10; }
        return y + h + 10;
    }

    private int drawHealth(GuiGraphics g, int x, int y, int w) {
        int h = 84;
        Ui.text(g, font, Ui.bold("HEALTH OVER TIME"), x, y, Ui.MUTED);
        y += 13;
        Ui.box(g, x, y, w, h, Ui.PANEL, Ui.BORDER);
        List<Float> hp = r.health;
        if (hp.size() < 2) {
            Ui.text(g, font, "Not enough data", x + 10, y + h / 2 - 4, Ui.MUTED);
            return y + h + 10;
        }
        int gx = x + 12, gw = w - 24, gh = h - 26, base = y + h - 12;
        float max = 20f;
        for (float f : hp) max = Math.max(max, f);
        for (int px = 0; px < gw; px++) {
            double pos = px / (double) (gw - 1) * (hp.size() - 1);
            int i0 = (int) Math.floor(pos);
            int i1 = Math.min(hp.size() - 1, i0 + 1);
            double v = hp.get(i0) + (hp.get(i1) - hp.get(i0)) * (pos - i0);
            int bh = (int) Math.round(Math.max(0, v) / max * gh);
            int col = v <= 6 ? Ui.BAD : v <= 12 ? Ui.WARN : Ui.GOOD;
            if (bh > 0) g.fill(gx + px, base - bh, gx + px + 1, base, (col & 0x00FFFFFF) | 0xAA000000);
            if (bh > 0) g.fill(gx + px, base - bh, gx + px + 1, base - bh + 1, col);
        }
        int lowY = base - (int) Math.round(6f / max * gh);
        for (int px = 0; px < gw; px += 4) g.fill(gx + px, lowY, gx + Math.min(gw, px + 2), lowY + 1, Ui.MUTED);
        Ui.text(g, font, "3 hearts", gx + 2, lowY - 10, Ui.MUTED);
        Ui.text(g, font, "0:00", gx, y + h - 10, Ui.MUTED);
        String end = Recording.fmt(r.ticks / 20);
        Ui.text(g, font, end, gx + gw - font.width(end), y + h - 10, Ui.MUTED);
        return y + h + 10;
    }

    @Override
    public void onClose() { minecraft.setScreen(parent); }

    @Override
    public boolean isPauseScreen() { return false; }
}
