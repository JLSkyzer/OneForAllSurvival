package dev.oneforallsurvival.casino.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.bench.client.BenchTheme;
import dev.oneforallsurvival.casino.fairness.FairMath;
import dev.oneforallsurvival.casino.fairness.FairReport;
import dev.oneforallsurvival.casino.fairness.RigSetting;
import dev.oneforallsurvival.casino.fairness.RiggingPackets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Le rapport du contrôleur d'équité, et le procès-verbal relu (feature 123). La molette fait défiler. */
public final class FairReportScreen extends Screen {

    private static final String K = "gui.oneforallsurvival.casino.fair.";
    private static final int W = 300;
    private static final int LINE = 10;
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.systemDefault());

    private record Row(FormattedCharSequence text, int color) {}

    private final FairReport report;
    private final boolean canSeal;
    private final List<Row> rows = new ArrayList<>();
    private int h;
    private int left;
    private int top;
    private int scroll;

    public FairReportScreen(FairReport report, boolean canSeal) {
        super(Component.translatable(canSeal ? K + "report.title" : K + "report.pv_title"));
        this.report = report;
        this.canSeal = canSeal;
    }

    public FairReport report() {
        return report;
    }

    private static Component setting(RigSetting s) {
        String key = s.mode().name().toLowerCase(Locale.ROOT);
        if (!s.rigged()) {
            return Component.translatable(K + "mode." + key);
        }
        Component force = Component.translatable(K + "strength." + s.strength().name().toLowerCase(Locale.ROOT));
        return s.mode() == RigSetting.Mode.HOUSE ? Component.translatable(K + "rig.current_house", force)
                : Component.translatable(K + "rig.current_player", s.targetName(), force);
    }

    private static Component who(String name) {
        return name.isEmpty() ? Component.translatable(K + "unknown") : Component.literal(name);
    }

    private static String when(long millis) {
        return TIME.format(Instant.ofEpochMilli(millis));
    }

    private void row(Component text, int color) {
        for (FormattedCharSequence part : font.split(text, W - 28)) {
            rows.add(new Row(part, color));
        }
    }

    private void build() {
        rows.clear();
        row(Component.translatable(K + "report.game", report.casino(), Component.translatable(report.game().nameKey()),
                report.position()), BenchTheme.TEXT);
        row(Component.translatable(K + "report.by", who(report.officer()), when(report.time())), BenchTheme.TEXT_DIM);
        if (!report.caseNumber().isEmpty()) {
            row(Component.translatable(K + "report.case", report.caseNumber()), BenchTheme.BRASS_LIGHT);
        }
        row(Component.empty(), BenchTheme.TEXT);
        row(Component.translatable(K + "report.setting"), BenchTheme.BRASS_LIGHT);
        row(setting(report.setting()), report.setting().rigged() ? BenchTheme.TEXT_BAD : BenchTheme.TEXT_OK);
        if (report.setting().rigged()) {
            row(Component.translatable(K + "report.set_by", who(report.setBy()), when(report.setAt())),
                    BenchTheme.TEXT);
        }
        row(Component.translatable(K + "report.history", report.history().size()), BenchTheme.TEXT_DIM);
        for (FairReport.Line line : report.history()) {
            Component author = line.note().equals("staff") ? Component.translatable(K + "report.staff")
                    : line.note().equals("removed") ? Component.translatable(K + "report.removed") : who(line.who());
            Component entry = Component.translatable(K + "report.history_line", when(line.time()), author,
                    setting(line.setting()));
            row(line.removedGame() ? Component.translatable(K + "report.gone", entry) : entry, BenchTheme.TEXT);
        }
        row(Component.empty(), BenchTheme.TEXT);
        row(Component.translatable(K + "report.figures", report.rounds()), BenchTheme.BRASS_LIGHT);
        String real = String.format(Locale.FRANCE, "%.1f %%", report.returnPercent());
        row(report.normalPercent() < 0 ? Component.translatable(K + "report.return_cards", real)
                : Component.translatable(K + "report.return", real,
                        String.format(Locale.FRANCE, "%.1f %%", report.normalPercent())), BenchTheme.TEXT);
        row(Component.translatable(K + "report.stakes", report.stake(), report.paid()), BenchTheme.TEXT_DIM);
        if (report.verdict() != FairMath.Verdict.TOO_FEW) {
            row(Component.translatable(report.z() >= 0 ? K + "report.gap_players" : K + "report.gap_house",
                    String.format(Locale.FRANCE, "%.1f", Math.abs(report.z()))), BenchTheme.TEXT_DIM);
        }
        row(Component.translatable(K + "verdict." + report.verdict().name().toLowerCase(Locale.ROOT)),
                switch (report.verdict()) {
                    case NORMAL -> BenchTheme.TEXT_OK;
                    case SUSPECT -> BenchTheme.BRASS_LIGHT;
                    case ABNORMAL -> BenchTheme.TEXT_BAD;
                    case TOO_FEW -> BenchTheme.TEXT_DIM;
                });
        row(Component.empty(), BenchTheme.TEXT);
        row(Component.translatable(K + "report.winners"), BenchTheme.BRASS_LIGHT);
        if (report.winners().isEmpty()) {
            row(Component.translatable(K + "report.no_winner"), BenchTheme.TEXT_DIM);
        }
        for (FairReport.Winner w : report.winners()) {
            row(Component.translatable(K + "report.winner", who(w.name()), w.rounds(), w.stake(), w.paid()),
                    BenchTheme.TEXT_BAD);
        }
    }

    @Override
    protected void init() {
        h = Math.min(height - 8, 232);
        left = (width - W) / 2;
        top = (height - h) / 2;
        build();
        scroll = Math.min(scroll, maxScroll());
        if (canSeal) {
            addRenderableWidget(Button.builder(Component.translatable(K + "report.seal"), b -> {
                BenchNetwork.CHANNEL.sendToServer(new RiggingPackets.Seal());
                onClose();
            }).bounds(left + 10, top + h - 24, 170, 18).build());
        }
        addRenderableWidget(Button.builder(Component.translatable(K + "report.close"), b -> onClose())
                .bounds(left + W - 70, top + h - 24, 60, 18).build());
    }

    private int visible() {
        return (h - 54) / LINE;
    }

    private int maxScroll() {
        return Math.max(0, rows.size() - visible());
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        scroll = (int) Math.max(0, Math.min(maxScroll(), scroll - Math.signum(delta) * 3));
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        BenchTheme.plate(g, left, top, W, h);
        g.drawString(font, title, left + 10, top + 9, BenchTheme.TEXT, false);
        BenchTheme.well(g, left + 8, top + 22, W - 16, visible() * LINE + 4);
        for (int i = 0; i < visible() && scroll + i < rows.size(); i++) {
            Row row = rows.get(scroll + i);
            g.drawString(font, row.text(), left + 14, top + 25 + i * LINE, row.color(), false);
        }
        if (scroll < maxScroll()) {
            g.drawString(font, "▼", left + W - 18, top + 9, BenchTheme.TEXT_DIM, false);
        }
        if (scroll > 0) {
            g.drawString(font, "▲", left + W - 28, top + 9, BenchTheme.TEXT_DIM, false);
        }
        super.render(g, mx, my, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
