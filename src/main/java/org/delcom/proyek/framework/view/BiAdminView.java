package org.delcom.proyek.framework.view;

import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import org.delcom.proyek.domain.entity.NlBiAdminStats;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.domain.repository.IUserRepository;
import org.delcom.proyek.framework.auth.AuthSession;
import org.delcom.proyek.usecase.NlBiUseCase;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Admin-only aggregate NL-BI analytics dashboard (FR-16).
 * Shows question volumes, failure rates, latency metrics, and satisfaction ratings without user transaction or question text.
 */
@Route(value = "bi-analytics", layout = MainLayout.class)
@PageTitle("Analitik NL-BI | Natural Language Business Intelligence")
public class BiAdminView extends VerticalLayout implements BeforeEnterObserver {

    private final NlBiUseCase nlBiUseCase;
    private final IUserRepository userRepository;

    private final Span totalQuestionsValue = new Span("0");
    private final Span failureRateValue = new Span("0.0%");
    private final Span avgLatencyValue = new Span("0 ms");
    private final Span p95LatencyValue = new Span("0 ms");
    private final Span positiveRateValue = new Span("0.0%");

    private final Div emptyBox = new Div();
    private final PageCard statusCard = new PageCard();
    private final PageCard modelCard = new PageCard();
    private final Grid<MetricRow> statusGrid = new Grid<>(MetricRow.class, false);
    private final Grid<MetricRow> modelGrid = new Grid<>(MetricRow.class, false);

    public BiAdminView(NlBiUseCase nlBiUseCase, IUserRepository userRepository) {
        this.nlBiUseCase = nlBiUseCase;
        this.userRepository = userRepository;

        addClassName("workspace-shell");
        setPadding(false);
        setSpacing(false);

        H1 heading = new H1("Analitik Pemakaian NL-BI");
        heading.addClassName("page-title");

        Paragraph privacyNote = new Paragraph(
                "Hanya menampilkan statistik agregat pemakaian dan kualitas jawaban. Isi pertanyaan dan data transaksi pengguna tidak ditampilkan."
        );
        privacyNote.addClassName("page-subtitle");

        Div summaryGrid = new Div(
                createCard("Total Pertanyaan", totalQuestionsValue, "balance"),
                createCard("Tingkat Gagal", failureRateValue, "expense"),
                createCard("Latensi Rata-rata", avgLatencyValue, ""),
                createCard("Latensi P95", p95LatencyValue, ""),
                createCard("Kepuasan Positif", positiveRateValue, "income")
        );
        summaryGrid.addClassName("summary-grid");

        Paragraph emptyTitle = new Paragraph("Belum ada pertanyaan NL-BI yang tercatat");
        emptyTitle.addClassName("empty-state-title");
        Paragraph emptyBody = new Paragraph(
                "Statistik status dan pemakaian model akan muncul setelah pengguna mengajukan pertanyaan di halaman utama."
        );
        emptyBody.addClassName("empty-state-body");
        emptyBox.addClassName("empty-state-box");
        emptyBox.add(emptyTitle, emptyBody);
        emptyBox.setVisible(false);

        GridStyles.apply(statusGrid);
        statusGrid.setAllRowsVisible(true);
        statusGrid.addColumn(MetricRow::label).setHeader("Status").setAutoWidth(true).setFlexGrow(1);
        statusGrid.addColumn(MetricRow::count).setHeader("Jumlah").setAutoWidth(true);

        GridStyles.apply(modelGrid);
        modelGrid.setAllRowsVisible(true);
        modelGrid.addColumn(MetricRow::label).setHeader("Model Perencana").setAutoWidth(true).setFlexGrow(1);
        modelGrid.addColumn(MetricRow::count).setHeader("Jumlah").setAutoWidth(true);

        statusCard.setWidthFull();
        H2 statusTitle = new H2("Distribusi Status Pertanyaan");
        statusTitle.getStyle().set("margin", "0").set("font-size", "1.05rem");
        statusCard.add(statusTitle, statusGrid);

        modelCard.setWidthFull();
        H2 modelTitle = new H2("Pemakaian Model");
        modelTitle.getStyle().set("margin", "0").set("font-size", "1.05rem");
        modelCard.add(modelTitle, modelGrid);

        Div tablesGrid = new Div(statusCard, modelCard);
        tablesGrid.addClassName("admin-tables-grid");

        add(heading, privacyNote, summaryGrid, emptyBox, tablesGrid);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        Optional<User> current = AuthSession.currentUser(userRepository);
        if (current.isEmpty() || !current.get().isAdmin()) {
            event.forwardTo(FinanceView.class);
            return;
        }
        try {
            NlBiAdminStats stats = nlBiUseCase.getAdminStats(current.get());
            totalQuestionsValue.setText(String.valueOf(stats.totalQuestions()));
            failureRateValue.setText(String.format(Locale.US, "%.1f%%", stats.failureRatePercent()));
            avgLatencyValue.setText(String.format(Locale.US, "%.0f ms", stats.averageDurationMs()));
            p95LatencyValue.setText(stats.p95DurationMs() + " ms");
            positiveRateValue.setText(String.format(Locale.US, "%.1f%%", stats.positiveRatingRatePercent()));

            boolean hasData = stats.totalQuestions() > 0;
            emptyBox.setVisible(!hasData);
            statusCard.setVisible(hasData);
            modelCard.setVisible(hasData);

            statusGrid.setItems(List.of(
                    new MetricRow("Berhasil (SUCCESS)", stats.successCount()),
                    new MetricRow("Data Kosong (EMPTY)", stats.emptyCount()),
                    new MetricRow("Klarifikasi (CLARIFY)", stats.clarifyCount()),
                    new MetricRow("Di Luar Cakupan (OUT_OF_SCOPE)", stats.outOfScopeCount()),
                    new MetricRow("Gagal (FAILED)", stats.failedCount())
            ));

            List<MetricRow> modelRows = stats.countByModel().entrySet().stream()
                    .map(Map.Entry::getKey)
                    .map(model -> new MetricRow(model, stats.countByModel().get(model)))
                    .toList();
            modelGrid.setItems(modelRows);
        } catch (ValidationException ex) {
            Notification.show(ex.getMessage(), 3500, Notification.Position.TOP_END)
                    .addThemeVariants(NotificationVariant.ERROR);
        }
    }

    private Div createCard(String labelText, Span valueSpan, String extraClass) {
        Div card = new Div();
        card.addClassName("summary-card");
        Span label = new Span(labelText);
        label.addClassName("summary-card-label");
        valueSpan.addClassName("summary-card-value");
        if (!extraClass.isEmpty()) {
            valueSpan.addClassName(extraClass);
        }
        card.add(label, valueSpan);
        return card;
    }

    private record MetricRow(String label, long count) {
    }
}
