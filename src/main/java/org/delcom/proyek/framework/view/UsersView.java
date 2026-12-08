package org.delcom.proyek.framework.view;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.avatar.Avatar;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.repository.IUserRepository;
import org.delcom.proyek.framework.auth.AuthSession;
import org.delcom.proyek.usecase.UserUseCase;

import java.util.Map;
import java.util.Optional;

/**
 * Admin-only view listing all registered users.
 */
@Route(value = "users", layout = MainLayout.class)
@PageTitle("Daftar Pengguna | Natural Language Business Intelligence")
public class UsersView extends VerticalLayout implements BeforeEnterObserver {

    private final UserUseCase userUseCase;
    private final IUserRepository userRepository;
    private final Grid<User> grid = new Grid<>(User.class, false);

    public UsersView(UserUseCase userUseCase, IUserRepository userRepository) {
        this.userUseCase = userUseCase;
        this.userRepository = userRepository;

        addClassName("workspace-shell");
        setPadding(false);
        setSpacing(false);

        H1 heading = new H1("Daftar Pengguna");
        heading.addClassName("page-title");

        Paragraph subtitle = new Paragraph("Pilih salah satu pengguna untuk meninjau catatan transaksinya secara baca-saja.");
        subtitle.addClassName("page-subtitle");

        GridStyles.apply(grid);
        grid.setHeight("520px");
        grid.addColumn(User::getId).setHeader("ID").setWidth("76px").setFlexGrow(0).setSortable(true);
        grid.addComponentColumn(user -> {
            if (user.getPhotoPath() != null && !user.getPhotoPath().isBlank()) {
                Image img = new Image(user.getPhotoPath(), "Foto " + user.getFullName());
                img.setWidth("44px");
                img.setHeight("44px");
                img.addClassName("proof-thumbnail");
                img.addClickListener(e ->
                        new ImagePreviewDialog("Foto: " + user.getFullName(), user.getPhotoPath()).open()
                );
                return img;
            }
            return new Avatar(user.getFullName());
        }).setHeader("Foto").setWidth("85px").setFlexGrow(0);
        grid.addColumn(User::getUsername).setHeader("Username").setAutoWidth(true).setSortable(true);
        grid.addColumn(User::getFullName).setHeader("Nama Lengkap").setAutoWidth(true).setFlexGrow(1).setSortable(true);
        grid.addColumn(user -> user.getRole().name()).setHeader("Peran").setAutoWidth(true).setSortable(true);
        grid.addComponentColumn(user -> {
            Button viewBtn = new Button("Lihat Transaksi", e -> UI.getCurrent().navigate(
                    UserTransactionsView.class,
                    QueryParameters.simple(Map.of("userId", String.valueOf(user.getId())))
            ));
            viewBtn.addThemeVariants(ButtonVariant.SMALL, ButtonVariant.PRIMARY);
            return viewBtn;
        }).setHeader("Tindakan").setAutoWidth(true);

        PageCard card = new PageCard();
        card.setWidthFull();
        card.add(grid);

        add(heading, subtitle, card);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        Optional<User> current = AuthSession.currentUser(userRepository);
        if (current.isEmpty() || !current.get().isAdmin()) {
            event.forwardTo(FinanceView.class);
            return;
        }
        grid.setItems(userUseCase.listUsers());
    }
}
