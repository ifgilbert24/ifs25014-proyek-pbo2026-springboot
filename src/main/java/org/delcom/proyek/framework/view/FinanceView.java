package org.delcom.proyek.framework.view;

import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.NativeButton;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.progressbar.ProgressBar;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;
import org.delcom.proyek.adapter.presenter.BiAnswerPresenter;
import org.delcom.proyek.adapter.presenter.FinancePresenter;
import org.delcom.proyek.domain.entity.BiConversationTurn;
import org.delcom.proyek.domain.entity.ChartType;
import org.delcom.proyek.domain.entity.ExecutiveInsight;
import org.delcom.proyek.domain.entity.GroupBy;
import org.delcom.proyek.domain.entity.GroupedDataPoint;
import org.delcom.proyek.domain.entity.NlQuestionRecord;
import org.delcom.proyek.domain.entity.PeriodComparison;
import org.delcom.proyek.domain.entity.PinnedInsightCard;
import org.delcom.proyek.domain.entity.QueryIntent;
import org.delcom.proyek.domain.entity.QueryResult;
import org.delcom.proyek.domain.entity.QuestionStatus;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.exception.DomainException;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.domain.repository.IUserRepository;
import org.delcom.proyek.framework.auth.AuthSession;
import org.delcom.proyek.usecase.CsvImportUseCase;
import org.delcom.proyek.usecase.FinanceUseCase;
import org.delcom.proyek.usecase.NlBiUseCase;
import org.delcom.proyek.usecase.PinnedInsightUseCase;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Focal Natural Language Business Intelligence workspace: executive auto-insights,
 * conversational ask studio with interactive drill-downs, and live pinned dashboard cards.
 */
@Route(value = "", layout = MainLayout.class)
@PageTitle("Workspace Analitik | Natural Language Business Intelligence")
public class FinanceView extends VerticalLayout implements BeforeEnterObserver {

    private final FinanceUseCase financeUseCase;
    private final NlBiUseCase nlBiUseCase;
    private final PinnedInsightUseCase pinnedInsightUseCase;
    private final CsvImportUseCase csvImportUseCase;
    private final FinancePresenter presenter;
    private final BiAnswerPresenter biPresenter;
    private final IUserRepository userRepository;

    private User currentUser;
    private int totalUserTransactions = 0;
    private final List<BiConversationTurn> conversationHistory = new ArrayList<>();

    private final Span datasetStatusPill = new Span("Menganalisis 0 baris data");
    private final Button quickLoadSampleBtn = new Button("Muat Data Contoh", actionIcon(VaadinIcon.TABLE));

    private final Div executiveInsightsGrid = new Div();

    private final TextField nlQuestionField = new TextField("Pertanyaan analisis bisnis");
    private final Button nlAskButton = new Button("Tanya Data", actionIcon(VaadinIcon.SEARCH));
    private final Div nlLoadingBox = new Div();
    private final Div nlEmptyStateBox = new Div();
    private final Div nlSuggestionsRow = new Div();
    private final Div nlResultContainer = new Div();

    private final Span pinnedCountBadge = new Span("0 kartu");
    private final Div pinnedEmptyBox = new Div();
    private final Div pinnedDashboardGrid = new Div();

    public FinanceView(
            FinanceUseCase financeUseCase,
            NlBiUseCase nlBiUseCase,
            PinnedInsightUseCase pinnedInsightUseCase,
            CsvImportUseCase csvImportUseCase,
            FinancePresenter presenter,
            BiAnswerPresenter biPresenter,
            IUserRepository userRepository
    ) {
        this.financeUseCase = financeUseCase;
        this.nlBiUseCase = nlBiUseCase;
        this.pinnedInsightUseCase = pinnedInsightUseCase;
        this.csvImportUseCase = csvImportUseCase;
        this.presenter = presenter;
        this.biPresenter = biPresenter;
        this.userRepository = userRepository;

        addClassName("workspace-shell");
        setPadding(false);
        setSpacing(false);

        add(
                buildPageHeader(),
                buildExecutiveInsightsSection(),
                buildNlBiWorkspace(),
                buildPinnedDashboardSection()
        );
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        AuthSession.currentUser(userRepository).ifPresent(user -> {
            this.currentUser = user;
            refreshWorkspace();
        });
    }

    private Div buildPageHeader() {
        H1 title = new H1("Workspace Analitik");
        title.addClassName("page-title");

        Paragraph subtitle = new Paragraph(
                "Ajukan pertanyaan bisnis dalam bahasa alami, gali detailnya, lalu sematkan metrik ke dashboard."
        );
        subtitle.addClassName("page-subtitle");

        datasetStatusPill.addClassName("dataset-status-pill");
        Div titleBlock = new Div(title, subtitle, datasetStatusPill);

        Button dataSourceBtn = new Button("Sumber Data", actionIcon(VaadinIcon.DATABASE),
                e -> UI.getCurrent().navigate(DataSourceView.class));
        quickLoadSampleBtn.addThemeVariants(ButtonVariant.PRIMARY);
        quickLoadSampleBtn.addClickListener(e -> handleLoadSampleDataset());

        Div actionsRow = new Div(dataSourceBtn, quickLoadSampleBtn);
        actionsRow.addClassName("quick-actions-row");

        Div headerRow = new Div(titleBlock, actionsRow);
        headerRow.addClassName("page-header-row");
        return headerRow;
    }

    private Div buildExecutiveInsightsSection() {
        executiveInsightsGrid.addClassName("executive-insights-grid");
        executiveInsightsGrid.getElement().setAttribute("role", "region");
        executiveInsightsGrid.getElement().setAttribute("aria-label", "Ringkasan insight otomatis");
        return executiveInsightsGrid;
    }

    private VerticalLayout buildNlBiWorkspace() {
        VerticalLayout card = new VerticalLayout();
        card.addClassName("nlbi-workspace");
        card.setPadding(false);
        card.setSpacing(true);
        card.setWidthFull();

        H2 sectionTitle = new H2("Tanya Data Bisnis");
        sectionTitle.getStyle().set("margin", "0").set("font-size", "1.12rem").set("color", "#14191F");

        Button resetChatBtn = new Button("Percakapan Baru", actionIcon(VaadinIcon.REFRESH), e -> {
            conversationHistory.clear();
            nlResultContainer.removeAll();
            nlResultContainer.setVisible(false);
            showSuccess("Konteks percakapan direset.");
        });
        resetChatBtn.addThemeVariants(ButtonVariant.SMALL);

        Button historyBtn = new Button("Riwayat", actionIcon(VaadinIcon.CLOCK), e -> openHistoryDialog());
        historyBtn.addThemeVariants(ButtonVariant.SMALL);

        HorizontalLayout headerRow = new HorizontalLayout(
                sectionTitle,
                new HorizontalLayout(resetChatBtn, historyBtn)
        );
        headerRow.setWidthFull();
        headerRow.setJustifyContentMode(FlexComponent.JustifyContentMode.BETWEEN);
        headerRow.setAlignItems(FlexComponent.Alignment.CENTER);
        headerRow.getStyle().set("flex-wrap", "wrap").set("gap", "0.5rem");

        nlQuestionField.setPlaceholder("Contoh: Bandingkan pengeluaran bulan ini dengan bulan lalu atau top 5 kategori biaya");
        nlQuestionField.setPrefixComponent(actionIcon(VaadinIcon.SEARCH));
        nlQuestionField.setClearButtonVisible(true);
        nlQuestionField.setMaxLength(NlBiUseCase.MAX_QUESTION_LENGTH);
        nlQuestionField.addKeyPressListener(Key.ENTER, e -> submitNlQuestion(nlQuestionField.getValue()));

        nlAskButton.addThemeVariants(ButtonVariant.PRIMARY);
        nlAskButton.addClickListener(e -> submitNlQuestion(nlQuestionField.getValue()));

        Div inputRow = new Div(nlQuestionField, nlAskButton);
        inputRow.addClassName("nlbi-ask-row");

        configureNlLoadingAndEmptyStates();

        nlSuggestionsRow.addClassName("nlbi-chips-row");

        nlResultContainer.setWidthFull();
        nlResultContainer.getElement().setAttribute("role", "region");
        nlResultContainer.getElement().setAttribute("aria-label", "Hasil analisis pertanyaan");
        nlResultContainer.setVisible(false);

        card.add(headerRow, inputRow, nlEmptyStateBox, nlSuggestionsRow, nlLoadingBox, nlResultContainer);
        return card;
    }

    private void configureNlLoadingAndEmptyStates() {
        ProgressBar nlProgress = new ProgressBar();
        nlProgress.setIndeterminate(true);
        nlProgress.setWidthFull();

        Span loadingLabel = new Span("Menyusun rencana kueri terstruktur dan menghitung data dari PostgreSQL...");
        loadingLabel.addClassName("nlbi-loading-text");

        nlLoadingBox.addClassName("nlbi-loading-box");
        nlLoadingBox.getElement().setAttribute("aria-live", "polite");
        nlLoadingBox.add(loadingLabel, nlProgress);
        nlLoadingBox.setVisible(false);

        Paragraph emptyTitle = new Paragraph("Dataset analitik Anda masih kosong");
        emptyTitle.addClassName("empty-state-title");
        Paragraph emptyBody = new Paragraph(
                "Muat data contoh UMKM dalam satu klik atau impor berkas CSV di halaman Sumber Data untuk langsung memulai analisis."
        );
        emptyBody.addClassName("empty-state-body");

        Button loadSampleBtn = new Button("Muat Data Contoh UMKM", actionIcon(VaadinIcon.TABLE),
                e -> handleLoadSampleDataset());
        loadSampleBtn.addThemeVariants(ButtonVariant.PRIMARY, ButtonVariant.SMALL);

        Button openDataSourceBtn = new Button("Buka Sumber Data", actionIcon(VaadinIcon.DATABASE),
                e -> UI.getCurrent().navigate(DataSourceView.class));
        openDataSourceBtn.addThemeVariants(ButtonVariant.SMALL);

        HorizontalLayout emptyActions = new HorizontalLayout(loadSampleBtn, openDataSourceBtn);
        emptyActions.getStyle().set("flex-wrap", "wrap");

        nlEmptyStateBox.addClassName("empty-state-box");
        nlEmptyStateBox.add(emptyTitle, emptyBody, emptyActions);
        nlEmptyStateBox.setVisible(false);
    }

    private PageCard buildPinnedDashboardSection() {
        H2 pinnedTitle = new H2("Dashboard Tersimpan");
        pinnedTitle.getStyle().set("margin", "0").set("font-size", "1.12rem").set("color", "#14191F");

        pinnedCountBadge.addClassName("category-badge");

        HorizontalLayout header = new HorizontalLayout(pinnedTitle, pinnedCountBadge);
        header.setAlignItems(FlexComponent.Alignment.CENTER);
        header.setJustifyContentMode(FlexComponent.JustifyContentMode.BETWEEN);
        header.setWidthFull();

        Paragraph emptyTitle = new Paragraph("Belum ada kartu insight yang disematkan");
        emptyTitle.addClassName("empty-state-title");
        Paragraph emptyBody = new Paragraph(
                "Ajukan pertanyaan di atas, lalu klik \"Sematkan ke Dashboard\" agar grafik atau metrik selalu ter-update otomatis."
        );
        emptyBody.addClassName("empty-state-body");

        pinnedEmptyBox.addClassName("empty-state-box");
        pinnedEmptyBox.add(emptyTitle, emptyBody);

        pinnedDashboardGrid.addClassName("pinned-dashboard-grid");

        PageCard card = new PageCard();
        card.setWidthFull();
        card.add(header, pinnedEmptyBox, pinnedDashboardGrid);
        return card;
    }

    private void refreshWorkspace() {
        if (currentUser == null) {
            return;
        }
        try {
            int userId = currentUser.getId();
            totalUserTransactions = financeUseCase.countTransactions(userId);
            datasetStatusPill.setText(
                    totalUserTransactions == 0
                            ? "0 baris data · Muat data contoh atau impor CSV"
                            : "Menganalisis " + totalUserTransactions + " baris data · Siap menjawab pertanyaan"
            );
            quickLoadSampleBtn.setVisible(totalUserTransactions == 0);

            refreshExecutiveInsights(userId);
            refreshNlBiAvailability(userId, totalUserTransactions);
            refreshPinnedDashboard();
        } catch (ValidationException ex) {
            showError(ex.getMessage());
        }
    }

    private void refreshExecutiveInsights(int userId) throws ValidationException {
        executiveInsightsGrid.removeAll();
        List<ExecutiveInsight> insights = nlBiUseCase.computeExecutiveInsights(userId);
        for (int i = 0; i < insights.size(); i++) {
            ExecutiveInsight insight = insights.get(i);
            NativeButton cardBtn = new NativeButton();
            cardBtn.addClassName("executive-card");
            cardBtn.addClassName("tone-" + insight.tone());
            cardBtn.setEnabled(totalUserTransactions > 0);

            Span label = new Span(insight.label());
            label.addClassName("executive-label");

            VaadinIcon iconType = i == 2
                    ? VaadinIcon.PIE_CHART
                    : ("negative".equals(insight.tone()) ? VaadinIcon.TRENDING_DOWN : VaadinIcon.TRENDING_UP);
            Icon metricIcon = actionIcon(iconType);
            metricIcon.addClassName("executive-card-icon");

            Div cardTop = new Div(label, metricIcon);
            cardTop.addClassName("executive-card-top");

            Span value = new Span(insight.value());
            value.addClassName("executive-value");
            value.addClassName("numeric-value");

            Span delta = new Span(insight.deltaText());
            delta.addClassName("executive-delta");
            delta.addClassName(insight.tone());

            Span hint = new Span(totalUserTransactions > 0 ? "Klik untuk analisis detail →" : "Menunggu dataset");
            hint.addClassName("executive-hint");

            cardBtn.add(cardTop, value, delta, hint);
            cardBtn.addClickListener(e -> {
                nlQuestionField.setValue(insight.drillDownQuestion());
                submitNlQuestion(insight.drillDownQuestion());
            });
            executiveInsightsGrid.add(cardBtn);
        }
    }

    private void refreshNlBiAvailability(int userId, int txCount) throws ValidationException {
        boolean hasTransactions = txCount > 0;
        nlQuestionField.setEnabled(hasTransactions);
        nlAskButton.setEnabled(hasTransactions);
        nlEmptyStateBox.setVisible(!hasTransactions);

        nlSuggestionsRow.removeAll();
        nlSuggestionsRow.setVisible(hasTransactions);
        if (hasTransactions) {
            List<String> suggestions = nlBiUseCase.suggestExampleQuestions(userId);
            for (String suggestion : suggestions) {
                Button chip = new Button(suggestion, e -> {
                    nlQuestionField.setValue(suggestion);
                    submitNlQuestion(suggestion);
                });
                chip.addThemeVariants(ButtonVariant.SMALL, ButtonVariant.TERTIARY);
                chip.addClassName("nlbi-chip");
                nlSuggestionsRow.add(chip);
            }
        }
    }

    private void refreshPinnedDashboard() {
        if (currentUser == null) {
            return;
        }
        try {
            List<PinnedInsightCard> cards = pinnedInsightUseCase.loadLiveDashboard(currentUser.getId());
            pinnedCountBadge.setText(cards.size() + " kartu");
            boolean empty = cards.isEmpty();
            pinnedEmptyBox.setVisible(empty);
            pinnedDashboardGrid.setVisible(!empty);
            pinnedDashboardGrid.removeAll();
            for (PinnedInsightCard card : cards) {
                pinnedDashboardGrid.add(renderPinnedCard(card));
            }
        } catch (ValidationException ex) {
            showError(ex.getMessage());
        }
    }

    private Div renderPinnedCard(PinnedInsightCard card) {
        Div box = new Div();
        box.addClassName("pinned-card");

        Span title = new Span(card.insight().title());
        title.addClassName("pinned-card-title");

        Span liveTag = new Span("Live");
        liveTag.addClassName("pinned-live-tag");

        Button rerunBtn = new Button("Tanya Ulang", actionIcon(VaadinIcon.SEARCH), e -> {
            nlQuestionField.setValue(card.insight().question());
            submitNlQuestion(card.insight().question());
        });
        rerunBtn.addThemeVariants(ButtonVariant.SMALL, ButtonVariant.TERTIARY);

        Button unpinBtn = new Button(actionIcon(VaadinIcon.CLOSE_SMALL), e -> {
            try {
                pinnedInsightUseCase.unpin(currentUser.getId(), card.insight().id());
                showSuccess("Kartu dilepas dari dashboard.");
                refreshPinnedDashboard();
            } catch (DomainException ex) {
                showError(ex.getMessage());
            }
        });
        unpinBtn.addThemeVariants(ButtonVariant.SMALL, ButtonVariant.TERTIARY);
        unpinBtn.setAriaLabel("Lepas kartu " + card.insight().title());

        HorizontalLayout actions = new HorizontalLayout(liveTag, rerunBtn, unpinBtn);
        actions.setAlignItems(FlexComponent.Alignment.CENTER);
        actions.setSpacing(false);
        actions.getStyle().set("gap", "0.25rem");

        HorizontalLayout header = new HorizontalLayout(title, actions);
        header.addClassName("pinned-card-header");
        header.setWidthFull();
        header.setJustifyContentMode(FlexComponent.JustifyContentMode.BETWEEN);
        header.setAlignItems(FlexComponent.Alignment.CENTER);

        Paragraph summary = new Paragraph(card.result().answerSummary());
        summary.addClassName("pinned-card-summary");

        box.add(header, summary);
        appendCompactCardBody(box, card.result());
        return box;
    }

    private void appendCompactCardBody(Div box, QueryResult result) {
        if (result.status() != QuestionStatus.SUCCESS) {
            return;
        }
        if (result.comparison() != null) {
            PeriodComparison cmp = result.comparison();
            Div grid = new Div();
            grid.addClassName("nlbi-compare-grid");
            grid.add(
                    createComparisonBox(cmp.currentPeriod().label(),
                            biPresenter.formatMetricValue(result.plan().metric(), cmp.currentValue()),
                            cmp.currentCount() + " data"),
                    createComparisonBox(cmp.previousPeriod().label(),
                            biPresenter.formatMetricValue(result.plan().metric(), cmp.previousValue()),
                            cmp.previousCount() + " data"),
                    createComparisonBox("Perubahan",
                            biPresenter.formatMetricValue(result.plan().metric(), Math.round(cmp.difference())),
                            cmp.percentageChange() == null
                                    ? "Pembanding 0"
                                    : String.format(Locale.US, "%+.1f%%", cmp.percentageChange()))
            );
            box.add(grid);
            return;
        }
        if (!result.groupedPoints().isEmpty()) {
            String svg = result.plan().chart() == ChartType.LINE
                    ? biPresenter.renderLineChartSvg(result.groupedPoints(), result.plan().metric())
                    : biPresenter.renderBarChartSvg(result.groupedPoints(), result.plan().metric());
            Div chartBox = new Div();
            chartBox.addClassName("nlbi-chart-box");
            chartBox.getElement().setProperty("innerHTML", svg);
            box.add(chartBox);
            return;
        }
        if (result.scalarValue() != null) {
            Span kpi = new Span(biPresenter.formatMetricValue(result.plan().metric(), result.scalarValue()));
            kpi.addClassName("nlbi-kpi-value");
            box.add(kpi);
            return;
        }
        if (!result.topTransactions().isEmpty()) {
            Transaction top = result.topTransactions().getFirst();
            Span topLine = new Span(
                    "#1 " + top.getDescription() + " · " + presenter.formatCurrency(top.getAmount())
            );
            topLine.addClassName("pinned-top-line");
            box.add(topLine);
        }
    }

    private void handleLoadSampleDataset() {
        if (currentUser == null) {
            return;
        }
        try {
            int inserted = csvImportUseCase.loadSampleBusinessDataset(currentUser.getId());
            showSuccess(inserted + " baris data contoh UMKM siap dianalisis.");
            refreshWorkspace();
        } catch (ValidationException ex) {
            showError(ex.getMessage());
        }
    }

    private void submitNlQuestion(String rawQuestion) {
        if (currentUser == null) {
            return;
        }
        String trimmed = rawQuestion == null ? "" : rawQuestion.trim();
        if (trimmed.isEmpty()) {
            showError("Pertanyaan wajib diisi.");
            return;
        }
        if (trimmed.length() > NlBiUseCase.MAX_QUESTION_LENGTH) {
            showError("Panjang pertanyaan maksimal " + NlBiUseCase.MAX_QUESTION_LENGTH + " karakter.");
            return;
        }

        UI ui = UI.getCurrent();
        int userId = currentUser.getId();
        List<BiConversationTurn> historySnapshot = List.copyOf(conversationHistory);
        nlLoadingBox.setVisible(true);
        nlAskButton.setEnabled(false);
        ui.setPollInterval(250);

        CompletableFuture.supplyAsync(() -> {
            try {
                return nlBiUseCase.ask(userId, trimmed, historySnapshot);
            } catch (DomainException ex) {
                throw new CompletionException(ex);
            }
        }).whenComplete((result, throwable) -> ui.access(() -> {
            nlLoadingBox.setVisible(false);
            nlAskButton.setEnabled(totalUserTransactions > 0);
            ui.setPollInterval(-1);
            if (throwable != null) {
                Throwable cause = throwable instanceof CompletionException && throwable.getCause() != null
                        ? throwable.getCause()
                        : throwable;
                showError("Gagal memproses pertanyaan: " + cause.getMessage());
                return;
            }
            if (result.status() != QuestionStatus.CLARIFY && result.status() != QuestionStatus.OUT_OF_SCOPE) {
                conversationHistory.add(new BiConversationTurn(trimmed, result.plan()));
            }
            renderNlBiResult(result);
        }));
    }

    private void renderNlBiResult(QueryResult result) {
        nlResultContainer.removeAll();
        nlResultContainer.setVisible(true);

        Div answerCard = new Div();
        answerCard.addClassName("nlbi-answer-card");

        Span verifiedPill = new Span(actionIcon(VaadinIcon.CHECK_CIRCLE_O), new Span("Verified SQL"));
        verifiedPill.addClassName("nlbi-verified-badge");

        Span metaLine = new Span(
                "Rencana kueri AI · Dihitung langsung dari dataset · " + result.durationMs() + " ms"
        );
        metaLine.addClassName("nlbi-meta-line");

        Div metaBar = new Div(verifiedPill, metaLine);
        metaBar.addClassName("nlbi-meta-bar");

        Paragraph summary = new Paragraph(result.answerSummary());
        summary.addClassName("nlbi-summary-text");

        answerCard.add(metaBar, summary);

        if (result.status() == QuestionStatus.CLARIFY && !result.plan().suggestedInterpretations().isEmpty()) {
            HorizontalLayout clarifyButtons = new HorizontalLayout();
            clarifyButtons.getStyle().set("flex-wrap", "wrap").set("gap", "0.5rem");
            for (String interpretation : result.plan().suggestedInterpretations()) {
                Button optionBtn = new Button(interpretation, e -> {
                    nlQuestionField.setValue(interpretation);
                    submitNlQuestion(interpretation);
                });
                optionBtn.addThemeVariants(ButtonVariant.SMALL, ButtonVariant.PRIMARY);
                clarifyButtons.add(optionBtn);
            }
            answerCard.add(clarifyButtons);
        } else if (result.status() == QuestionStatus.SUCCESS) {
            renderSuccessVisualization(answerCard, result);
            renderDrillDownBar(answerCard, result);
        }

        Pre explanationPre = new Pre(result.explanationText() + "\n\nRencana Kueri (JSON):\n" + result.planJson());
        explanationPre.addClassName("nlbi-plan-pre");
        Details howItWorks = new Details("Lihat cara menghitung", explanationPre);
        howItWorks.setWidthFull();
        answerCard.add(howItWorks);

        answerCard.add(buildResultActionRow(result));
        nlResultContainer.add(answerCard);
    }

    private void renderSuccessVisualization(Div answerCard, QueryResult result) {
        if (result.comparison() != null) {
            PeriodComparison cmp = result.comparison();
            Div compGrid = new Div();
            compGrid.addClassName("nlbi-compare-grid");
            compGrid.add(
                    createComparisonBox(cmp.currentPeriod().label(),
                            biPresenter.formatMetricValue(result.plan().metric(), cmp.currentValue()),
                            cmp.currentCount() + " data"),
                    createComparisonBox(cmp.previousPeriod().label(),
                            biPresenter.formatMetricValue(result.plan().metric(), cmp.previousValue()),
                            cmp.previousCount() + " data"),
                    createComparisonBox("Selisih & Perubahan",
                            biPresenter.formatMetricValue(result.plan().metric(), Math.round(cmp.difference())),
                            cmp.percentageChange() == null
                                    ? "Pembanding 0"
                                    : String.format(Locale.US, "%+.1f%%", cmp.percentageChange()))
            );
            answerCard.add(compGrid);
            return;
        }

        if (result.plan().intent() == QueryIntent.TOP_N && !result.topTransactions().isEmpty()) {
            Grid<Transaction> topGrid = new Grid<>(Transaction.class, false);
            GridStyles.apply(topGrid);
            topGrid.setAllRowsVisible(true);
            topGrid.addColumn(Transaction::getDescription).setHeader("Keterangan").setAutoWidth(true).setFlexGrow(2);
            topGrid.addColumn(Transaction::getCategory).setHeader("Kategori").setAutoWidth(true);
            topGrid.addColumn(tx -> presenter.formatCurrency(tx.getAmount()))
                    .setHeader("Jumlah").setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
            topGrid.addColumn(tx -> presenter.formatType(tx.getType())).setHeader("Tipe").setAutoWidth(true);
            topGrid.addColumn(tx -> presenter.formatDateTime(tx.getCreatedAt())).setHeader("Waktu").setAutoWidth(true);
            topGrid.setItems(result.topTransactions());
            answerCard.add(topGrid);
            return;
        }

        if (!result.groupedPoints().isEmpty()) {
            String svg = result.plan().chart() == ChartType.LINE
                    ? biPresenter.renderLineChartSvg(result.groupedPoints(), result.plan().metric())
                    : biPresenter.renderBarChartSvg(result.groupedPoints(), result.plan().metric());
            Div chartBox = new Div();
            chartBox.addClassName("nlbi-chart-box");
            chartBox.getElement().setProperty("innerHTML", svg);
            answerCard.add(chartBox);
            return;
        }

        if (result.scalarValue() != null) {
            Span kpiValue = new Span(biPresenter.formatMetricValue(result.plan().metric(), result.scalarValue()));
            kpiValue.addClassName("nlbi-kpi-value");
            answerCard.add(kpiValue);
        }
    }

    private void renderDrillDownBar(Div answerCard, QueryResult result) {
        if (result.groupedPoints().isEmpty()) {
            return;
        }
        Span label = new Span("Gali lebih dalam:");
        label.addClassName("nlbi-meta-line");

        Div row = new Div(label);
        row.addClassName("drilldown-row");

        int limit = Math.min(5, result.groupedPoints().size());
        for (int i = 0; i < limit; i++) {
            GroupedDataPoint point = result.groupedPoints().get(i);
            String followUp = buildDrillDownQuestion(result.plan().groupBy(), point.label());
            Button chip = new Button("Gali: " + point.label() + " →", e -> {
                nlQuestionField.setValue(followUp);
                submitNlQuestion(followUp);
            });
            chip.addThemeVariants(ButtonVariant.SMALL, ButtonVariant.TERTIARY);
            chip.addClassName("drilldown-chip");
            row.add(chip);
        }
        answerCard.add(row);
    }

    private static String buildDrillDownQuestion(GroupBy groupBy, String pointLabel) {
        if (groupBy == GroupBy.CATEGORY) {
            return "5 transaksi terbesar " + pointLabel + " bulan ini";
        }
        if (groupBy == GroupBy.TYPE) {
            return "5 " + pointLabel.toLowerCase(Locale.ROOT) + " terbesar bulan ini";
        }
        return "Pengeluaran per kategori bulan ini";
    }

    private Div createComparisonBox(String titleText, String valueText, String subText) {
        Div box = new Div();
        box.addClassName("nlbi-compare-box");
        Span title = new Span(titleText);
        title.addClassName("ledger-metric-label");
        Span value = new Span(valueText);
        value.addClassName("ledger-metric-value");
        Span sub = new Span(subText);
        sub.getStyle().set("font-size", "0.82rem").set("color", "#4B5563");
        box.add(title, value, sub);
        return box;
    }

    private HorizontalLayout buildResultActionRow(QueryResult result) {
        TextField commentField = new TextField();
        commentField.setPlaceholder("Catatan umpan balik (opsional)...");
        commentField.setAriaLabel("Catatan umpan balik jawaban");
        commentField.setWidth("min(240px, 100%)");

        Button thumbUpBtn = new Button("Berguna", actionIcon(VaadinIcon.THUMBS_UP));
        thumbUpBtn.addThemeVariants(ButtonVariant.SMALL);
        thumbUpBtn.getElement().setAttribute("aria-pressed", "false");

        Button thumbDownBtn = new Button("Kurang Tepat", actionIcon(VaadinIcon.THUMBS_DOWN));
        thumbDownBtn.addThemeVariants(ButtonVariant.SMALL);
        thumbDownBtn.getElement().setAttribute("aria-pressed", "false");

        thumbUpBtn.addClickListener(e -> {
            if (submitFeedback(result.questionId(), 1, commentField.getValue())) {
                thumbUpBtn.addClassName("feedback-btn-active");
                thumbUpBtn.setText("Berguna (Dipilih)");
                thumbUpBtn.getElement().setAttribute("aria-pressed", "true");
                thumbDownBtn.removeClassName("feedback-btn-active");
                thumbDownBtn.setText("Kurang Tepat");
                thumbDownBtn.getElement().setAttribute("aria-pressed", "false");
            }
        });

        thumbDownBtn.addClickListener(e -> {
            if (submitFeedback(result.questionId(), -1, commentField.getValue())) {
                thumbDownBtn.addClassName("feedback-btn-active");
                thumbDownBtn.setText("Kurang Tepat (Dipilih)");
                thumbDownBtn.getElement().setAttribute("aria-pressed", "true");
                thumbUpBtn.removeClassName("feedback-btn-active");
                thumbUpBtn.setText("Berguna");
                thumbUpBtn.getElement().setAttribute("aria-pressed", "false");
            }
        });

        HorizontalLayout row = new HorizontalLayout();
        row.setWidthFull();
        row.getStyle().set("flex-wrap", "wrap").set("margin-top", "0.35rem");
        row.setAlignItems(FlexComponent.Alignment.CENTER);

        if (result.status() == QuestionStatus.SUCCESS
                && result.plan().intent() != QueryIntent.CLARIFY
                && result.plan().intent() != QueryIntent.OUT_OF_SCOPE) {
            Button pinBtn = new Button("Sematkan ke Dashboard", actionIcon(VaadinIcon.PIN), e -> {
                try {
                    pinnedInsightUseCase.pin(
                            currentUser.getId(),
                            result.question(),
                            result.question(),
                            result.planJson()
                    );
                    showSuccess("Insight disematkan ke Dashboard Tersimpan.");
                    refreshPinnedDashboard();
                } catch (DomainException ex) {
                    showError(ex.getMessage());
                }
            });
            pinBtn.addThemeVariants(ButtonVariant.SMALL, ButtonVariant.PRIMARY);
            row.add(pinBtn);
        }

        row.add(thumbUpBtn, thumbDownBtn, commentField);

        if (result.status() == QuestionStatus.SUCCESS) {
            String csvContent = biPresenter.toCsv(result);
            DownloadHandler csvHandler = DownloadHandler.fromInputStream(event -> {
                byte[] bytes = csvContent.getBytes(StandardCharsets.UTF_8);
                return new DownloadResponse(
                        new ByteArrayInputStream(bytes),
                        "hasil-nlbi-" + result.questionId() + ".csv",
                        "text/csv; charset=utf-8",
                        bytes.length
                );
            });
            Anchor exportLink = new Anchor(csvHandler, "");
            exportLink.add(actionIcon(VaadinIcon.DOWNLOAD), new Span("Ekspor CSV"));
            exportLink.addClassName("nlbi-export-link");
            exportLink.getElement().setAttribute("download", true);
            row.add(exportLink);
        }
        return row;
    }

    private boolean submitFeedback(int questionId, int rating, String comment) {
        if (currentUser == null) {
            return false;
        }
        try {
            nlBiUseCase.submitFeedback(currentUser.getId(), questionId, rating, comment);
            showSuccess("Terima kasih atas penilaian Anda.");
            return true;
        } catch (DomainException ex) {
            showError(ex.getMessage());
            return false;
        }
    }

    private void openHistoryDialog() {
        if (currentUser == null) {
            return;
        }
        Dialog dialog = new Dialog();
        dialog.addClassName("cashflow-modal");
        dialog.setWidth("min(760px, 95vw)");

        Span badge = new Span("Riwayat");
        badge.addClassName("modal-header-badge");
        Span title = new Span("Riwayat Pertanyaan Anda");
        title.addClassName("modal-header-title");
        HorizontalLayout header = new HorizontalLayout(badge, title);
        header.addClassName("cashflow-modal-header");
        dialog.getHeader().add(header);

        Grid<NlQuestionRecord> historyGrid = new Grid<>(NlQuestionRecord.class, false);
        GridStyles.apply(historyGrid);
        historyGrid.setHeight("320px");
        historyGrid.addColumn(r -> presenter.formatDateTime(r.createdAt())).setHeader("Waktu").setAutoWidth(true);
        historyGrid.addColumn(NlQuestionRecord::question).setHeader("Pertanyaan").setAutoWidth(true).setFlexGrow(2);
        historyGrid.addColumn(r -> r.status().name()).setHeader("Status").setAutoWidth(true);
        historyGrid.addColumn(r -> r.rating() == null ? "-" : (r.rating() > 0 ? "Berguna" : "Kurang Tepat"))
                .setHeader("Nilai").setAutoWidth(true);
        historyGrid.addComponentColumn(record -> {
            Button rerunBtn = new Button("Tanya Lagi", e -> {
                dialog.close();
                nlQuestionField.setValue(record.question());
                submitNlQuestion(record.question());
            });
            rerunBtn.addThemeVariants(ButtonVariant.SMALL);

            Button deleteBtn = new Button("Hapus", e -> {
                try {
                    nlBiUseCase.deleteHistoryItem(currentUser.getId(), record.id());
                    historyGrid.setItems(nlBiUseCase.listHistory(currentUser.getId()));
                    showSuccess("Riwayat pertanyaan dihapus.");
                } catch (DomainException ex) {
                    showError(ex.getMessage());
                }
            });
            deleteBtn.addThemeVariants(ButtonVariant.SMALL, ButtonVariant.ERROR);
            return new HorizontalLayout(rerunBtn, deleteBtn);
        }).setHeader("Tindakan").setAutoWidth(true);

        try {
            historyGrid.setItems(nlBiUseCase.listHistory(currentUser.getId()));
        } catch (ValidationException ex) {
            showError(ex.getMessage());
        }

        dialog.add(historyGrid);
        HorizontalLayout footer = new HorizontalLayout(new Button("Tutup", e -> dialog.close()));
        footer.addClassName("cashflow-modal-footer");
        dialog.getFooter().add(footer);
        dialog.open();
    }

    private static Icon actionIcon(VaadinIcon vaadinIcon) {
        Icon icon = vaadinIcon.create();
        icon.setSize("16px");
        icon.getElement().setAttribute("aria-hidden", "true");
        return icon;
    }

    private void showSuccess(String msg) {
        Notification.show(msg, 3000, Notification.Position.TOP_END)
                .addThemeVariants(NotificationVariant.SUCCESS);
    }

    private void showError(String msg) {
        Notification.show(msg, 4000, Notification.Position.TOP_END)
                .addThemeVariants(NotificationVariant.ERROR);
    }
}
