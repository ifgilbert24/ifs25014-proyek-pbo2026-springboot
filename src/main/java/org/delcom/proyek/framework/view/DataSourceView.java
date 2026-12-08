package org.delcom.proyek.framework.view;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Image;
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
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.streams.InMemoryUploadHandler;
import com.vaadin.flow.server.streams.UploadHandler;
import org.delcom.proyek.adapter.presenter.FinancePresenter;
import org.delcom.proyek.adapter.storage.FileStorage;
import org.delcom.proyek.domain.entity.AiGeneratedTransaction;
import org.delcom.proyek.domain.entity.SortOption;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionCategories;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.entity.TransactionTypeFilter;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.exception.DomainException;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.domain.repository.IUserRepository;
import org.delcom.proyek.framework.auth.AuthSession;
import org.delcom.proyek.usecase.CsvImportUseCase;
import org.delcom.proyek.usecase.FinanceAiUseCase;
import org.delcom.proyek.usecase.FinanceUseCase;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Data source management view for importing CSV business datasets, loading sample UMKM data,
 * extracting transactions from free text, and maintaining ledger records.
 */
@Route(value = "data", layout = MainLayout.class)
@PageTitle("Sumber Data | Natural Language Business Intelligence")
public class DataSourceView extends VerticalLayout implements BeforeEnterObserver {

    private final FinanceUseCase financeUseCase;
    private final FinanceAiUseCase financeAiUseCase;
    private final CsvImportUseCase csvImportUseCase;
    private final FinancePresenter presenter;
    private final FileStorage fileStorage;
    private final IUserRepository userRepository;

    private User currentUser;
    private int totalUserTransactions = 0;

    private final Span balanceValue = new Span("Rp 0.00");
    private final Span totalIncomeValue = new Span("Rp 0.00");
    private final Span totalExpenseValue = new Span("Rp 0.00");
    private final Span totalCountValue = new Span("0");

    private final Span filteredCountLabel = new Span("0 baris");
    private final TextField searchField = new TextField();
    private final ComboBox<TransactionTypeFilter> typeFilterBox = new ComboBox<>();
    private final ComboBox<String> categoryFilterBox = new ComboBox<>();
    private final ComboBox<SortOption> sortOptionBox = new ComboBox<>();
    private final Div ledgerEmptyBox = new Div();
    private final Paragraph ledgerEmptyBody = new Paragraph();
    private final Button ledgerEmptyActionBtn = new Button();
    private final Grid<Transaction> grid = new Grid<>(Transaction.class, false);

    public DataSourceView(
            FinanceUseCase financeUseCase,
            FinanceAiUseCase financeAiUseCase,
            CsvImportUseCase csvImportUseCase,
            FinancePresenter presenter,
            FileStorage fileStorage,
            IUserRepository userRepository
    ) {
        this.financeUseCase = financeUseCase;
        this.financeAiUseCase = financeAiUseCase;
        this.csvImportUseCase = csvImportUseCase;
        this.presenter = presenter;
        this.fileStorage = fileStorage;
        this.userRepository = userRepository;

        addClassName("workspace-shell");
        setPadding(false);
        setSpacing(false);

        add(buildPageHeader(), buildLedgerStrip(), buildTransactionLedgerCard());
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        AuthSession.currentUser(userRepository).ifPresent(user -> {
            this.currentUser = user;
            refreshData();
        });
    }

    private Div buildPageHeader() {
        H1 title = new H1("Sumber Data");
        title.addClassName("page-title");

        Paragraph subtitle = new Paragraph(
                "Kelola dataset analitik Anda lewat impor CSV bisnis, data contoh UMKM, ekstraksi AI, atau input manual."
        );
        subtitle.addClassName("page-subtitle");

        Div titleBlock = new Div(title, subtitle);

        Button toWorkspaceBtn = new Button("Workspace Analitik", actionIcon(VaadinIcon.DASHBOARD),
                e -> UI.getCurrent().navigate(FinanceView.class));
        Button importCsvBtn = new Button("Import CSV", actionIcon(VaadinIcon.UPLOAD), e -> openCsvImportDialog());
        importCsvBtn.addThemeVariants(ButtonVariant.PRIMARY);
        Button sampleBtn = new Button("Muat Data Contoh", actionIcon(VaadinIcon.TABLE), e -> handleLoadSampleDataset());
        Button generateAiButton = new Button("Generate AI", e -> openAiDialog());
        Button addIncomeButton = new Button("Pemasukan", actionIcon(VaadinIcon.PLUS),
                e -> openTransactionDialog(null, TransactionType.INCOME));
        addIncomeButton.addThemeVariants(ButtonVariant.SUCCESS);
        Button addExpenseButton = new Button("Pengeluaran", actionIcon(VaadinIcon.PLUS),
                e -> openTransactionDialog(null, TransactionType.EXPENSE));
        addExpenseButton.addThemeVariants(ButtonVariant.ERROR);

        Div actionsRow = new Div(toWorkspaceBtn, importCsvBtn, sampleBtn, generateAiButton, addIncomeButton, addExpenseButton);
        actionsRow.addClassName("quick-actions-row");

        Div headerRow = new Div(titleBlock, actionsRow);
        headerRow.addClassName("page-header-row");
        return headerRow;
    }

    private Div buildLedgerStrip() {
        Div strip = new Div();
        strip.addClassName("ledger-strip");
        strip.getElement().setAttribute("role", "region");
        strip.getElement().setAttribute("aria-label", "Ringkasan dataset transaksi");

        Div balanceCell = createLedgerCell("Arus Bersih", balanceValue, "");
        balanceCell.addClassName("ledger-cell-primary");

        strip.add(
                balanceCell,
                createLedgerCell("Total Pemasukan", totalIncomeValue, "income"),
                createLedgerCell("Total Pengeluaran", totalExpenseValue, "expense"),
                createLedgerCell("Total Baris Data", totalCountValue, "")
        );
        return strip;
    }

    private Div createLedgerCell(String labelText, Span valueSpan, String extraClass) {
        Div cell = new Div();
        cell.addClassName("ledger-cell");
        Span label = new Span(labelText);
        label.addClassName("ledger-metric-label");
        valueSpan.addClassName("ledger-metric-value");
        if (!extraClass.isEmpty()) {
            valueSpan.addClassName(extraClass);
        }
        cell.add(label, valueSpan);
        return cell;
    }

    private PageCard buildTransactionLedgerCard() {
        H2 ledgerTitle = new H2("Tabel Dataset Transaksi");
        ledgerTitle.getStyle().set("margin", "0").set("font-size", "1.1rem").set("color", "#14191F");

        filteredCountLabel.addClassName("category-badge");

        HorizontalLayout titleHeader = new HorizontalLayout(ledgerTitle, filteredCountLabel);
        titleHeader.setAlignItems(FlexComponent.Alignment.CENTER);
        titleHeader.setJustifyContentMode(FlexComponent.JustifyContentMode.BETWEEN);
        titleHeader.setWidthFull();

        Div toolbar = buildToolbar();
        configureLedgerEmptyBox();
        configureGrid();

        PageCard tableCard = new PageCard();
        tableCard.setWidthFull();
        tableCard.add(titleHeader, toolbar, ledgerEmptyBox, grid);
        return tableCard;
    }

    private Div buildToolbar() {
        searchField.setAriaLabel("Cari keterangan transaksi");
        searchField.setPlaceholder("Cari keterangan...");
        searchField.setPrefixComponent(actionIcon(VaadinIcon.SEARCH));
        searchField.setClearButtonVisible(true);
        searchField.setValueChangeMode(ValueChangeMode.LAZY);
        searchField.setWidth("220px");
        searchField.addValueChangeListener(e -> refreshGrid());

        typeFilterBox.setAriaLabel("Filter tipe transaksi");
        typeFilterBox.setItems(TransactionTypeFilter.values());
        typeFilterBox.setItemLabelGenerator(TransactionTypeFilter::label);
        typeFilterBox.setValue(TransactionTypeFilter.ALL);
        typeFilterBox.setWidth("150px");
        typeFilterBox.addValueChangeListener(e -> refreshGrid());

        categoryFilterBox.setAriaLabel("Filter kategori transaksi");
        categoryFilterBox.setPlaceholder("Semua Kategori");
        categoryFilterBox.setClearButtonVisible(true);
        categoryFilterBox.setWidth("165px");
        categoryFilterBox.addValueChangeListener(e -> refreshGrid());

        sortOptionBox.setAriaLabel("Urutkan transaksi");
        sortOptionBox.setItems(SortOption.values());
        sortOptionBox.setItemLabelGenerator(SortOption::label);
        sortOptionBox.setValue(SortOption.NEWEST_FIRST);
        sortOptionBox.setWidth("175px");
        sortOptionBox.addValueChangeListener(e -> refreshGrid());

        Button reloadButton = new Button("Muat Ulang", actionIcon(VaadinIcon.REFRESH), e -> refreshData());

        Div toolbar = new Div(searchField, typeFilterBox, categoryFilterBox, sortOptionBox, reloadButton);
        toolbar.addClassName("ledger-toolbar");
        return toolbar;
    }

    private void configureLedgerEmptyBox() {
        Paragraph emptyTitle = new Paragraph("Belum ada baris data ditampilkan");
        emptyTitle.addClassName("empty-state-title");
        ledgerEmptyBody.addClassName("empty-state-body");
        ledgerEmptyActionBtn.addThemeVariants(ButtonVariant.SMALL, ButtonVariant.PRIMARY);
        ledgerEmptyActionBtn.addClickListener(e -> {
            if (totalUserTransactions == 0) {
                openCsvImportDialog();
            } else {
                searchField.clear();
                typeFilterBox.setValue(TransactionTypeFilter.ALL);
                categoryFilterBox.clear();
                sortOptionBox.setValue(SortOption.NEWEST_FIRST);
                refreshGrid();
            }
        });

        ledgerEmptyBox.addClassName("empty-state-box");
        ledgerEmptyBox.add(emptyTitle, ledgerEmptyBody, ledgerEmptyActionBtn);
        ledgerEmptyBox.setVisible(false);
    }

    private void configureGrid() {
        GridStyles.apply(grid);
        grid.setHeight("440px");

        grid.addColumn(Transaction::getId)
                .setHeader("ID")
                .setWidth("72px")
                .setFlexGrow(0)
                .setSortable(true);

        grid.addColumn(Transaction::getDescription)
                .setHeader("Keterangan")
                .setAutoWidth(true)
                .setFlexGrow(2)
                .setSortable(true);

        grid.addComponentColumn(tx -> {
                    Span badge = new Span(tx.getCategory());
                    badge.addClassName("category-badge");
                    return badge;
                })
                .setHeader("Kategori")
                .setAutoWidth(true)
                .setComparator(Comparator.comparing(Transaction::getCategory))
                .setSortable(true);

        grid.addColumn(tx -> presenter.formatCurrency(tx.getAmount()))
                .setHeader("Jumlah")
                .setTextAlign(ColumnTextAlign.END)
                .setAutoWidth(true)
                .setComparator(Comparator.comparingLong(Transaction::getAmount))
                .setSortable(true);

        grid.addComponentColumn(tx -> {
                    Span badge = new Span(presenter.formatType(tx.getType()));
                    badge.addClassName("type-badge");
                    badge.addClassName(tx.getType() == TransactionType.INCOME ? "income" : "expense");
                    return badge;
                })
                .setHeader("Tipe")
                .setAutoWidth(true)
                .setComparator(Comparator.comparing(tx -> tx.getType().name()))
                .setSortable(true);

        grid.addComponentColumn(tx -> {
                    if (tx.getProofPath() == null || tx.getProofPath().isBlank()) {
                        return new Span("-");
                    }
                    Image thumb = new Image(tx.getProofPath(), "Bukti " + tx.getDescription());
                    thumb.setWidth("44px");
                    thumb.setHeight("44px");
                    thumb.addClassName("proof-thumbnail");
                    thumb.addClassName("clickable-proof");
                    thumb.addClickListener(e ->
                            new ImagePreviewDialog("Bukti: " + tx.getDescription(), tx.getProofPath()).open()
                    );
                    return thumb;
                })
                .setHeader("Bukti")
                .setWidth("88px")
                .setFlexGrow(0);

        grid.addColumn(tx -> presenter.formatDateTime(tx.getCreatedAt()))
                .setHeader("Waktu")
                .setAutoWidth(true)
                .setComparator(Comparator.comparing(Transaction::getCreatedAt))
                .setSortable(true);

        grid.addComponentColumn(tx -> {
                    Button editBtn = new Button("Ubah", actionIcon(VaadinIcon.EDIT),
                            e -> openTransactionDialog(tx, tx.getType()));
                    editBtn.addThemeVariants(ButtonVariant.SMALL);

                    Button deleteBtn = new Button("Hapus", actionIcon(VaadinIcon.TRASH),
                            e -> openDeleteConfirmation(tx));
                    deleteBtn.addThemeVariants(ButtonVariant.SMALL, ButtonVariant.ERROR);

                    return new HorizontalLayout(editBtn, deleteBtn);
                })
                .setHeader("Tindakan")
                .setAutoWidth(true);
    }

    private void handleLoadSampleDataset() {
        if (currentUser == null) {
            return;
        }
        try {
            int inserted = csvImportUseCase.loadSampleBusinessDataset(currentUser.getId());
            showSuccess(inserted + " baris data contoh UMKM berhasil dimuat. Siap dianalisis di Workspace Analitik.");
            refreshData();
        } catch (ValidationException ex) {
            showError(ex.getMessage());
        }
    }

    private void openCsvImportDialog() {
        if (currentUser == null) {
            return;
        }
        Dialog dialog = new Dialog();
        dialog.addClassName("cashflow-modal");
        dialog.setWidth("min(680px, 94vw)");

        Span badge = new Span("CSV");
        badge.addClassName("modal-header-badge");
        Span title = new Span("Import Dataset Bisnis (CSV)");
        title.addClassName("modal-header-title");
        HorizontalLayout header = new HorizontalLayout(badge, title);
        header.addClassName("cashflow-modal-header");
        dialog.getHeader().add(header);

        Paragraph guide = new Paragraph(
                "Unggah berkas .csv (maks 5 MB, maks 500 baris) atau tempel teks CSV dengan urutan 5 kolom:"
        );
        guide.getStyle().set("margin", "0");

        Pre formatPreview = new Pre("""
                tanggal,deskripsi,kategori,tipe,nominal
                2026-12-01,Penjualan Paket Pro,Penjualan,INCOME,12500000
                2026-12-03,Biaya Kirim Ekspedisi,Logistik,EXPENSE,850000""");
        formatPreview.addClassName("csv-template-pre");

        TextArea csvTextArea = new TextArea("Pratinjau / Tempel Konten CSV");
        csvTextArea.setWidthFull();
        csvTextArea.setMinHeight("160px");
        csvTextArea.setPlaceholder("Tempel baris CSV di sini atau unggah file .csv di atas...");

        Span uploadStatus = new Span("Mendukung pemisah koma (,) atau titik koma (;).");
        uploadStatus.getStyle().set("font-size", "0.84rem").set("color", "#4B5563");

        InMemoryUploadHandler uploadHandler = UploadHandler.inMemory((metadata, data) ->
                dialog.getUI().ifPresent(ui -> ui.access(() -> {
                    String text = new String(data, StandardCharsets.UTF_8);
                    csvTextArea.setValue(text);
                    uploadStatus.setText("Berkas dimuat: " + metadata.fileName() + " (" + data.length + " byte)");
                    showSuccess("Berkas CSV siap diimpor.");
                }))
        );

        Upload csvUpload = new Upload(uploadHandler);
        csvUpload.setAcceptedFileTypes("text/csv", ".csv");
        csvUpload.setMaxFiles(1);
        csvUpload.setMaxFileSize(5 * 1024 * 1024);
        csvUpload.setDropAllowed(true);
        csvUpload.setWidthFull();
        csvUpload.addFileRejectedListener(ev -> showError(ev.getErrorMessage()));

        Button cancelBtn = new Button("Batal", e -> dialog.close());
        Button importBtn = new Button("Impor Data", actionIcon(VaadinIcon.CHECK));
        importBtn.addThemeVariants(ButtonVariant.PRIMARY);
        importBtn.addClickListener(e -> {
            try {
                int count = csvImportUseCase.importCsv(currentUser.getId(), csvTextArea.getValue());
                showSuccess(count + " baris dataset CSV berhasil diimpor.");
                dialog.close();
                refreshData();
            } catch (ValidationException ex) {
                showError(ex.getMessage());
            }
        });

        VerticalLayout content = new VerticalLayout(guide, formatPreview, csvUpload, uploadStatus, csvTextArea);
        content.setPadding(false);
        content.setSpacing(true);
        dialog.add(content);

        HorizontalLayout footer = new HorizontalLayout(cancelBtn, importBtn);
        footer.addClassName("cashflow-modal-footer");
        dialog.getFooter().add(footer);
        dialog.open();
    }

    private void refreshData() {
        if (currentUser == null) {
            return;
        }
        try {
            int userId = currentUser.getId();
            totalUserTransactions = financeUseCase.countTransactions(userId);
            totalCountValue.setText(String.valueOf(totalUserTransactions));
            totalIncomeValue.setText(presenter.formatCurrency(financeUseCase.getTotalIncome(userId)));
            totalExpenseValue.setText(presenter.formatCurrency(financeUseCase.getTotalExpense(userId)));
            balanceValue.setText(presenter.formatCurrency(financeUseCase.getBalance(userId)));

            refreshCategoryFilterOptions(userId);
            refreshGrid();
        } catch (ValidationException ex) {
            showError(ex.getMessage());
        }
    }

    private void refreshCategoryFilterOptions(int userId) throws ValidationException {
        String selected = categoryFilterBox.getValue();
        Set<String> categories = new LinkedHashSet<>(TransactionCategories.DEFAULTS);
        for (Transaction tx : financeUseCase.listTransactions(userId)) {
            categories.add(tx.getCategory());
        }
        categoryFilterBox.setItems(categories);
        if (selected != null && categories.contains(selected)) {
            categoryFilterBox.setValue(selected);
        }
    }

    private void refreshGrid() {
        if (currentUser == null) {
            return;
        }
        try {
            List<Transaction> items = financeUseCase.listTransactions(
                    currentUser.getId(),
                    searchField.getValue(),
                    typeFilterBox.getValue(),
                    categoryFilterBox.getValue(),
                    sortOptionBox.getValue()
            );
            filteredCountLabel.setText(items.size() + " baris");
            boolean hasItems = !items.isEmpty();
            grid.setVisible(hasItems);
            ledgerEmptyBox.setVisible(!hasItems);
            if (!hasItems) {
                if (totalUserTransactions == 0) {
                    ledgerEmptyBody.setText(
                            "Belum ada baris data. Impor CSV bisnis atau muat data contoh UMKM untuk mulai menganalisis."
                    );
                    ledgerEmptyActionBtn.setText("Import CSV");
                } else {
                    ledgerEmptyBody.setText(
                            "Tidak ada baris data yang cocok dengan pencarian atau filter saat ini."
                    );
                    ledgerEmptyActionBtn.setText("Reset Filter");
                }
            }
            grid.setItems(items);
        } catch (ValidationException ex) {
            showError(ex.getMessage());
        }
    }

    private void openTransactionDialog(Transaction existing, TransactionType defaultType) {
        boolean isEdit = existing != null;
        Dialog dialog = new Dialog();
        dialog.addClassName("cashflow-modal");
        dialog.setWidth("min(520px, 92vw)");

        Span badge = new Span(isEdit ? "Edit" : "Baru");
        badge.addClassName("modal-header-badge");
        Span title = new Span(isEdit ? "Ubah Transaksi" : "Tambah " + defaultType.label());
        title.addClassName("modal-header-title");
        HorizontalLayout header = new HorizontalLayout(badge, title);
        header.addClassName("cashflow-modal-header");
        dialog.getHeader().add(header);

        TextField descriptionField = new TextField("Keterangan");
        descriptionField.setWidthFull();
        descriptionField.setPlaceholder("Contoh: Penjualan Paket Pro / Biaya Logistik");

        TextField amountField = new TextField("Jumlah (Rp)");
        amountField.setWidthFull();
        amountField.setPlaceholder("Contoh: 150000");

        ComboBox<TransactionType> typeBox = new ComboBox<>("Tipe Transaksi");
        typeBox.setItems(TransactionType.values());
        typeBox.setItemLabelGenerator(TransactionType::label);
        typeBox.setWidthFull();
        typeBox.setValue(isEdit ? existing.getType() : defaultType);

        ComboBox<String> categoryBox = new ComboBox<>("Kategori");
        categoryBox.setItems(TransactionCategories.DEFAULTS);
        categoryBox.setAllowCustomValue(true);
        categoryBox.addCustomValueSetListener(ev -> categoryBox.setValue(ev.getDetail()));
        categoryBox.setWidthFull();
        categoryBox.setValue(isEdit ? existing.getCategory() : TransactionCategories.DEFAULT_CATEGORY);

        final String[] uploadedProofPath = {isEdit ? existing.getProofPath() : null};
        Span proofInfo = new Span(
                uploadedProofPath[0] != null ? "Bukti saat ini: " + uploadedProofPath[0] : "Belum ada bukti terunggah"
        );
        proofInfo.getStyle().set("font-size", "0.85rem").set("color", "#4B5563");

        ProgressBar uploadProgress = new ProgressBar();
        uploadProgress.setIndeterminate(true);
        uploadProgress.setVisible(false);

        InMemoryUploadHandler uploadHandler = UploadHandler.inMemory((metadata, data) ->
                dialog.getUI().ifPresent(ui -> ui.access(() -> {
                    uploadProgress.setVisible(true);
                    try {
                        uploadedProofPath[0] = fileStorage.save(metadata.fileName(), data);
                        proofInfo.setText("Bukti siap disimpan: " + metadata.fileName());
                        showSuccess("Bukti transaksi berhasil diunggah.");
                    } catch (ValidationException ex) {
                        showError(ex.getMessage());
                    } finally {
                        uploadProgress.setVisible(false);
                    }
                }))
        );

        Upload proofUpload = new Upload(uploadHandler);
        proofUpload.setAcceptedFileTypes("image/png", "image/jpeg", "image/webp", ".png", ".jpg", ".jpeg", ".webp");
        proofUpload.setMaxFiles(1);
        proofUpload.setMaxFileSize(5 * 1024 * 1024);
        proofUpload.setDropAllowed(true);
        proofUpload.setWidthFull();
        proofUpload.addFileRejectedListener(ev -> showError(ev.getErrorMessage()));

        if (isEdit) {
            descriptionField.setValue(existing.getDescription());
            amountField.setValue(String.valueOf(existing.getAmount()));
        }

        ProgressBar saveProgress = new ProgressBar();
        saveProgress.setIndeterminate(true);
        saveProgress.setVisible(false);

        VerticalLayout form = new VerticalLayout(
                descriptionField,
                amountField,
                typeBox,
                categoryBox,
                proofUpload,
                uploadProgress,
                proofInfo,
                saveProgress
        );
        form.setPadding(false);
        form.setSpacing(true);
        dialog.add(form);

        Button cancelBtn = new Button("Batal", e -> dialog.close());
        Button saveBtn = new Button("Simpan");
        saveBtn.addThemeVariants(ButtonVariant.PRIMARY);
        saveBtn.addClickListener(e -> {
            saveProgress.setVisible(true);
            saveBtn.setEnabled(false);
            try {
                long parsedAmount = FinanceUseCase.parseAmountText(amountField.getValue());
                Transaction saved;
                if (isEdit) {
                    saved = financeUseCase.updateTransaction(
                            currentUser.getId(),
                            existing.getId(),
                            descriptionField.getValue(),
                            parsedAmount,
                            typeBox.getValue(),
                            categoryBox.getValue(),
                            uploadedProofPath[0]
                    );
                } else {
                    saved = financeUseCase.addTransaction(
                            currentUser.getId(),
                            descriptionField.getValue(),
                            parsedAmount,
                            typeBox.getValue(),
                            categoryBox.getValue(),
                            uploadedProofPath[0]
                    );
                }
                showSuccess("Tersimpan: " + presenter.formatTransactionLine(saved));
                dialog.close();
                refreshData();
            } catch (DomainException ex) {
                showError(ex.getMessage());
            } finally {
                saveProgress.setVisible(false);
                saveBtn.setEnabled(true);
            }
        });

        HorizontalLayout footer = new HorizontalLayout(cancelBtn, saveBtn);
        footer.addClassName("cashflow-modal-footer");
        dialog.getFooter().add(footer);
        dialog.open();
    }

    private void openDeleteConfirmation(Transaction tx) {
        Dialog dialog = new Dialog();
        dialog.addClassName("cashflow-modal");
        dialog.setWidth("min(460px, 92vw)");

        Span badge = new Span("Konfirmasi");
        badge.addClassName("modal-header-badge");
        Span title = new Span("Hapus Baris Data");
        title.addClassName("modal-header-title");
        HorizontalLayout header = new HorizontalLayout(badge, title);
        header.addClassName("cashflow-modal-header");
        dialog.getHeader().add(header);

        ProgressBar deleteProgress = new ProgressBar();
        deleteProgress.setIndeterminate(true);
        deleteProgress.setVisible(false);

        Paragraph message = new Paragraph(
                "Yakin ingin menghapus data " + presenter.formatTransactionLine(tx) + "?"
        );
        dialog.add(new VerticalLayout(message, deleteProgress));

        Button cancelBtn = new Button("Batal", e -> dialog.close());
        Button confirmBtn = new Button("Hapus");
        confirmBtn.addThemeVariants(ButtonVariant.PRIMARY, ButtonVariant.ERROR);
        confirmBtn.addClickListener(e -> {
            deleteProgress.setVisible(true);
            confirmBtn.setEnabled(false);
            try {
                financeUseCase.deleteTransaction(currentUser.getId(), tx.getId());
                showSuccess("Baris data berhasil dihapus.");
                dialog.close();
                refreshData();
            } catch (DomainException ex) {
                showError(ex.getMessage());
            } finally {
                deleteProgress.setVisible(false);
                confirmBtn.setEnabled(true);
            }
        });

        HorizontalLayout footer = new HorizontalLayout(cancelBtn, confirmBtn);
        footer.addClassName("cashflow-modal-footer");
        dialog.getFooter().add(footer);
        dialog.open();
    }

    private void openAiDialog() {
        Dialog dialog = new Dialog();
        dialog.addClassName("cashflow-modal");
        dialog.setWidth("min(740px, 94vw)");

        Span badge = new Span("Ekstraksi");
        badge.addClassName("modal-header-badge");
        Span title = new Span("Generate Transaksi dari Prompt");
        title.addClassName("modal-header-title");
        HorizontalLayout header = new HorizontalLayout(badge, title);
        header.addClassName("cashflow-modal-header");
        dialog.getHeader().add(header);

        TextArea promptArea = new TextArea("Catatan Keuangan / Bisnis Bebas");
        promptArea.setWidthFull();
        promptArea.setMinHeight("100px");
        promptArea.setPlaceholder("Contoh: Penjualan paket pro 5000000, bayar logistik 350000, beli bahan baku 1200000");

        ProgressBar aiProgress = new ProgressBar();
        aiProgress.setIndeterminate(true);
        aiProgress.setVisible(false);

        List<AiGeneratedTransaction> generatedItems = new ArrayList<>();
        Grid<AiGeneratedTransaction> previewGrid = new Grid<>(AiGeneratedTransaction.class, false);
        GridStyles.apply(previewGrid);
        previewGrid.setHeight("240px");
        previewGrid.addColumn(AiGeneratedTransaction::description).setHeader("Keterangan").setAutoWidth(true).setFlexGrow(2);
        previewGrid.addComponentColumn(item -> {
            ComboBox<String> catSelect = new ComboBox<>();
            catSelect.setAriaLabel("Kategori untuk " + item.description());
            catSelect.setItems(TransactionCategories.DEFAULTS);
            catSelect.setAllowCustomValue(true);
            catSelect.setValue(item.category());
            catSelect.setWidth("150px");
            catSelect.addValueChangeListener(ev -> replaceCategory(generatedItems, item, ev.getValue()));
            catSelect.addCustomValueSetListener(ev -> {
                catSelect.setValue(ev.getDetail());
                replaceCategory(generatedItems, item, ev.getDetail());
            });
            return catSelect;
        }).setHeader("Kategori (Saran AI)").setAutoWidth(true);
        previewGrid.addColumn(item -> presenter.formatCurrency(item.amount()))
                .setHeader("Jumlah").setTextAlign(ColumnTextAlign.END).setAutoWidth(true);
        previewGrid.addColumn(item -> presenter.formatType(item.type())).setHeader("Tipe").setAutoWidth(true);

        Button closeBtn = new Button("Tutup", e -> dialog.close());
        Button processBtn = new Button("Proses Prompt");
        Button saveAllBtn = new Button("Tambahkan ke Dataset");
        saveAllBtn.addThemeVariants(ButtonVariant.PRIMARY);
        saveAllBtn.setEnabled(false);

        processBtn.addClickListener(e -> {
            String prompt = promptArea.getValue();
            if (prompt == null || prompt.isBlank()) {
                showError("Prompt catatan wajib diisi.");
                return;
            }
            UI ui = UI.getCurrent();
            aiProgress.setVisible(true);
            processBtn.setEnabled(false);
            saveAllBtn.setEnabled(false);
            ui.setPollInterval(250);

            CompletableFuture.supplyAsync(() -> {
                try {
                    return financeAiUseCase.generateTransactions(prompt);
                } catch (DomainException ex) {
                    throw new CompletionException(ex);
                }
            }).whenComplete((result, throwable) -> ui.access(() -> {
                aiProgress.setVisible(false);
                processBtn.setEnabled(true);
                ui.setPollInterval(-1);
                if (throwable != null) {
                    Throwable cause = throwable instanceof CompletionException && throwable.getCause() != null
                            ? throwable.getCause()
                            : throwable;
                    showError("Gagal memproses prompt: " + cause.getMessage());
                    return;
                }
                generatedItems.clear();
                generatedItems.addAll(result);
                previewGrid.setItems(generatedItems);
                saveAllBtn.setEnabled(!generatedItems.isEmpty());
                showSuccess("Berhasil mengekstrak " + generatedItems.size() + " baris data.");
            }));
        });

        saveAllBtn.addClickListener(e -> {
            aiProgress.setVisible(true);
            saveAllBtn.setEnabled(false);
            try {
                List<Transaction> saved = financeAiUseCase.saveGeneratedTransactions(
                        currentUser.getId(),
                        generatedItems
                );
                showSuccess(saved.size() + " baris data disimpan.");
                dialog.close();
                refreshData();
            } catch (ValidationException ex) {
                showError(ex.getMessage());
                saveAllBtn.setEnabled(true);
            } finally {
                aiProgress.setVisible(false);
            }
        });

        VerticalLayout content = new VerticalLayout(promptArea, aiProgress, previewGrid);
        content.setPadding(false);
        content.setSpacing(true);
        dialog.add(content);

        HorizontalLayout footer = new HorizontalLayout(closeBtn, processBtn, saveAllBtn);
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

    private static void replaceCategory(
            List<AiGeneratedTransaction> items,
            AiGeneratedTransaction target,
            String newCategory
    ) {
        int idx = items.indexOf(target);
        if (idx >= 0) {
            items.set(idx, new AiGeneratedTransaction(
                    target.description(),
                    target.amount(),
                    target.type(),
                    newCategory
            ));
        }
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
