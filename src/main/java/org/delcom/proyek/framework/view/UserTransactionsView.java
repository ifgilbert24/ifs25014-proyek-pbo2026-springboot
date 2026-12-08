package org.delcom.proyek.framework.view;

import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import org.delcom.proyek.adapter.presenter.FinancePresenter;
import org.delcom.proyek.domain.entity.SortOption;
import org.delcom.proyek.domain.entity.Transaction;
import org.delcom.proyek.domain.entity.TransactionType;
import org.delcom.proyek.domain.entity.TransactionTypeFilter;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.domain.repository.IUserRepository;
import org.delcom.proyek.framework.auth.AuthSession;
import org.delcom.proyek.usecase.FinanceUseCase;
import org.delcom.proyek.usecase.UserUseCase;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Admin-only read-only view for inspecting another user's cashflow transactions.
 */
@Route(value = "user-transactions", layout = MainLayout.class)
@PageTitle("Transaksi Pengguna | Natural Language Business Intelligence")
public class UserTransactionsView extends VerticalLayout implements BeforeEnterObserver {

    private final UserUseCase userUseCase;
    private final FinanceUseCase financeUseCase;
    private final FinancePresenter presenter;
    private final IUserRepository userRepository;

    private final ComboBox<User> userSelector = new ComboBox<>("Pilih Pengguna (Baca-Saja)");
    private final Span balanceValue = new Span("Rp 0.00");
    private final Span totalIncomeValue = new Span("Rp 0.00");
    private final Span totalExpenseValue = new Span("Rp 0.00");
    private final Span totalCountValue = new Span("0");
    private final Div emptyBox = new Div();
    private final Grid<Transaction> grid = new Grid<>(Transaction.class, false);

    public UserTransactionsView(
            UserUseCase userUseCase,
            FinanceUseCase financeUseCase,
            FinancePresenter presenter,
            IUserRepository userRepository
    ) {
        this.userUseCase = userUseCase;
        this.financeUseCase = financeUseCase;
        this.presenter = presenter;
        this.userRepository = userRepository;

        addClassName("workspace-shell");
        setPadding(false);
        setSpacing(false);

        H1 heading = new H1("Peninjauan Transaksi Pengguna");
        heading.addClassName("page-title");

        Paragraph subtitle = new Paragraph("Tampilan baca-saja untuk satu pengguna pada satu waktu.");
        subtitle.addClassName("page-subtitle");

        userSelector.setWidth("min(380px, 100%)");
        userSelector.setItemLabelGenerator(presenter::formatUserSummary);
        userSelector.addValueChangeListener(e -> loadUserTransactions(e.getValue()));

        Div balanceCell = createCell("Saldo Bersih", balanceValue, "");
        balanceCell.addClassName("ledger-cell-primary");

        Div ledgerStrip = new Div(
                balanceCell,
                createCell("Total Pemasukan", totalIncomeValue, "income"),
                createCell("Total Pengeluaran", totalExpenseValue, "expense"),
                createCell("Jumlah Transaksi", totalCountValue, "")
        );
        ledgerStrip.addClassName("ledger-strip");

        Paragraph emptyTitle = new Paragraph("Pengguna ini belum memiliki transaksi");
        emptyTitle.addClassName("empty-state-title");
        Paragraph emptyBody = new Paragraph("Pilih pengguna lain di atas atau tunggu hingga pengguna mencatat transaksi.");
        emptyBody.addClassName("empty-state-body");
        emptyBox.addClassName("empty-state-box");
        emptyBox.add(emptyTitle, emptyBody);
        emptyBox.setVisible(false);

        configureGrid();

        PageCard card = new PageCard();
        card.setWidthFull();
        card.add(userSelector, emptyBox, grid);

        add(heading, subtitle, ledgerStrip, card);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        Optional<User> current = AuthSession.currentUser(userRepository);
        if (current.isEmpty() || !current.get().isAdmin()) {
            event.forwardTo(FinanceView.class);
            return;
        }
        List<User> users = userUseCase.listUsers();
        userSelector.setItems(users);

        Optional<String> requestedId = event.getLocation().getQueryParameters().getSingleParameter("userId");
        User selected = requestedId.flatMap(idText -> parseUserId(idText, users))
                .orElse(users.isEmpty() ? null : users.getFirst());
        userSelector.setValue(selected);
        loadUserTransactions(selected);
    }

    private Optional<User> parseUserId(String text, List<User> users) {
        try {
            int id = Integer.parseInt(text.trim());
            return users.stream().filter(u -> u.getId() == id).findFirst();
        } catch (NumberFormatException ignored) {
            return Optional.empty();
        }
    }

    private void loadUserTransactions(User targetUser) {
        if (targetUser == null) {
            grid.setItems(List.of());
            grid.setVisible(false);
            emptyBox.setVisible(true);
            totalCountValue.setText("0");
            totalIncomeValue.setText(presenter.formatCurrency(0));
            totalExpenseValue.setText(presenter.formatCurrency(0));
            balanceValue.setText(presenter.formatCurrency(0));
            return;
        }
        try {
            int uid = targetUser.getId();
            totalCountValue.setText(String.valueOf(financeUseCase.countTransactions(uid)));
            totalIncomeValue.setText(presenter.formatCurrency(financeUseCase.getTotalIncome(uid)));
            totalExpenseValue.setText(presenter.formatCurrency(financeUseCase.getTotalExpense(uid)));
            balanceValue.setText(presenter.formatCurrency(financeUseCase.getBalance(uid)));
            List<Transaction> items = financeUseCase.listTransactions(
                    uid, null, TransactionTypeFilter.ALL, SortOption.NEWEST_FIRST
            );
            grid.setVisible(!items.isEmpty());
            emptyBox.setVisible(items.isEmpty());
            grid.setItems(items);
        } catch (ValidationException ex) {
            Notification.show(ex.getMessage(), 3500, Notification.Position.TOP_END)
                    .addThemeVariants(NotificationVariant.ERROR);
        }
    }

    private void configureGrid() {
        GridStyles.apply(grid);
        grid.setHeight("440px");
        grid.addColumn(Transaction::getId).setHeader("ID").setWidth("76px").setFlexGrow(0).setSortable(true);
        grid.addColumn(Transaction::getDescription).setHeader("Keterangan").setAutoWidth(true).setFlexGrow(2).setSortable(true);
        grid.addComponentColumn(tx -> {
            Span badge = new Span(tx.getCategory());
            badge.addClassName("category-badge");
            return badge;
        }).setHeader("Kategori").setAutoWidth(true).setSortable(true);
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
        }).setHeader("Tipe").setAutoWidth(true);
        grid.addComponentColumn(tx -> {
            if (tx.getProofPath() == null || tx.getProofPath().isBlank()) {
                return new Span("-");
            }
            Image thumb = new Image(tx.getProofPath(), "Bukti " + tx.getDescription());
            thumb.setWidth("44px");
            thumb.setHeight("44px");
            thumb.addClassName("proof-thumbnail");
            thumb.addClickListener(e ->
                    new ImagePreviewDialog("Bukti: " + tx.getDescription(), tx.getProofPath()).open()
            );
            return thumb;
        }).setHeader("Bukti").setWidth("88px").setFlexGrow(0);
        grid.addColumn(tx -> presenter.formatDateTime(tx.getCreatedAt())).setHeader("Waktu").setAutoWidth(true).setSortable(true);
    }

    private Div createCell(String labelText, Span valueSpan, String extraClass) {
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
}
