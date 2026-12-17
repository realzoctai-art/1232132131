package com.matchrecorder.ui;

import com.matchrecorder.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** The F9 screen: a clean list of your recorded matches. Click one to open its analysis. */
public class RecordingsScreen extends Screen {
    private record Row(Recording r, Analysis a) {}

    private static final int LIST_TOP = 56, CARD_H = 38, GAP = 6, DEL_W = 50;
    private static final SimpleDateFormat DATE = new SimpleDateFormat("MMM d, HH:mm");

    private final Screen parent;
    private final List<Row> rows = new ArrayList<>();
    private int page;
    private String confirmDelete;

    public RecordingsScreen(Screen parent) {
        super(Component.literal("Match Recordings"));
        this.parent = parent;
        for (Recording r : RecordingStore.loadAll()) rows.add(new Row(r, Analyzer.analyze(r)));
    }

    private int panelW() { return Math.min(width - 32, 440); }
    private int left() { return (width - panelW()) / 2; }
    private int perPage() { return Math.max(1, (height - LIST_TOP - 46 + GAP) / (CARD_H + GAP)); }

    @Override
    protected void init() { rebuild(); }

    private void rebuild() {
        clearWidgets();
        int pp = perPage();
        int pages = Math.max(1, (rows.size() + pp - 1) / pp);
        page = Math.min(page, pages - 1);
        int x = left(), w = panelW();

        for (int i = 0; i < pp; i++) {
            int idx = page * pp + i;
            if (idx >= rows.size()) break;
            Row row = rows.get(idx);
            int y = LIST_TOP + i * (CARD_H + GAP);

            addRenderableWidget(new Ui.Flat(x, y, w - DEL_W - 6, CARD_H,
                (g, px, py, pw, ph, hov) -> paintCard(g, px, py, pw, ph, hov, row),
                b -> minecraft.setScreen(new AnalysisScreen(this, row.r(), row.a()))));

            addRenderableWidget(new Ui.Flat(x + w - DEL_W, y, DEL_W, CARD_H,
                (g, px, py, pw, ph, hov) -> {
                    boolean sure = row.r().id.equals(confirmDelete);
                    Ui.box(g, px, py, pw, ph, sure ? 0xFF3A1D1D : Ui.PANEL, sure ? Ui.BAD : (hov ? Ui.BAD : Ui.BORDER));
                    String s = sure ? "Sure?" : "Delete";
                    Ui.text(g, font, s, px + (pw - font.width(s)) / 2, py + (ph - font.lineHeight) / 2 + 1, sure || hov ? Ui.BAD : Ui.MUTED);
                },
                b -> {
                    if (row.r().id.equals(confirmDelete)) {
                        RecordingStore.delete(row.r());
                        rows.remove(row);
                        confirmDelete = null;
                    } else {
                        confirmDelete = row.r().id;
                    }
                    rebuild();
                }));
        }

        int fy = height - 30;
        if (pages > 1) {
            addRenderableWidget(Ui.pill(font, x, fy, 60, 20, "< Prev", b -> { if (page > 0) { page--; rebuild(); } }));
            addRenderableWidget(Ui.pill(font, x + 66, fy, 60, 20, "Next >", b -> { if (page < pages - 1) { page++; rebuild(); } }));
        }
        addRenderableWidget(Ui.pill(font, x + w - 70, fy, 70, 20, "Close", b -> onClose()));
    }

    private void paintCard(GuiGraphics g, int x, int y, int w, int h, boolean hov, Row row) {
        Recording r = row.r();
        Analysis a = row.a();
        Ui.box(g, x, y, w, h, hov ? Ui.PANEL_HOVER : Ui.PANEL, hov ? Ui.ACCENT : Ui.BORDER);
        int res = r.died ? Ui.BAD : (r.kills > 0 ? Ui.GOOD : Ui.MUTED);
        g.fill(x + 1, y + 1, x + 4, y + h - 1, res);

        String title = r.opponent.isEmpty() ? "Match" : "vs " + r.opponent;
        Ui.text(g, font, Ui.bold(title), x + 12, y + 7, Ui.TEXT);

        String result = r.died ? "Lost" : (r.kills > 0 ? "Won" : "");
        String sub = Recording.fmt(r.ticks / 20) + "  |  " + a.mode.label + "  |  " + r.hitsLanded + " - " + r.hitsTaken + " hits  |  "
            + DATE.format(new Date(r.startedAt)) + (result.isEmpty() ? "" : "  |  " + result);
        Ui.text(g, font, sub, x + 12, y + 21, Ui.MUTED);

        int gc = Ui.gradeColor(a.grade);
        int bx = x + w - 40, by = y + (h - 26) / 2;
        Ui.box(g, bx, by, 30, 26, 0xFF11151B, gc);
        Component gl = Ui.bold(a.grade);
        Ui.text(g, font, gl, bx + (30 - font.width(gl)) / 2, by + 9, gc);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // drawn in render() instead: flat dark background, no blur
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, Ui.BG);
        int x = left();
        Ui.text(g, font, Ui.bold("Match Recordings"), x, 16, Ui.TEXT);
        Ui.text(g, font, "Press " + Config.keyName(Config.get().toggleKey) + " in a match to start / stop recording. Click a match for its analysis.",
            x, 31, Ui.MUTED);

        if (rows.isEmpty()) {
            String a = "No recordings yet";
            String b = "Press " + Config.keyName(Config.get().toggleKey) + " when a fight starts and again when it ends.";
            Ui.text(g, font, Ui.bold(a), (width - font.width(Ui.bold(a))) / 2, height / 2 - 10, Ui.TEXT);
            Ui.text(g, font, b, (width - font.width(b)) / 2, height / 2 + 4, Ui.MUTED);
        }
        super.render(g, mx, my, pt);
    }

    @Override
    public void onClose() { minecraft.setScreen(parent); }

    @Override
    public boolean isPauseScreen() { return false; }
}
