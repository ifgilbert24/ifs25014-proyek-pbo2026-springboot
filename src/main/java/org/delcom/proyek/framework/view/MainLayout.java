package org.delcom.proyek.framework.view;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.applayout.AppLayout;
import com.vaadin.flow.component.applayout.DrawerToggle;
import com.vaadin.flow.component.avatar.Avatar;
import com.vaadin.flow.component.contextmenu.MenuItem;
import com.vaadin.flow.component.contextmenu.SubMenu;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.menubar.MenuBar;
import com.vaadin.flow.component.menubar.MenuBarVariant;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.sidenav.SideNav;
import com.vaadin.flow.component.sidenav.SideNavItem;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.repository.IUserRepository;
import org.delcom.proyek.framework.auth.AuthSession;

import java.util.Optional;

/**
 * Main application shell using Vaadin 25 Aura layout, SideNav navigation, and user profile menu.
 */
public class MainLayout extends AppLayout implements BeforeEnterObserver {

    private final IUserRepository userRepository;
    private final HorizontalLayout userHeaderArea = new HorizontalLayout();
    private final VerticalLayout drawerContent = new VerticalLayout();

    public MainLayout(IUserRepository userRepository) {
        this.userRepository = userRepository;

        DrawerToggle toggle = new DrawerToggle();
        toggle.setAriaLabel("Buka atau tutup menu navigasi");

        Span monogram = new Span("BI");
        monogram.addClassName("brand-monogram");
        monogram.getElement().setAttribute("aria-hidden", "true");

        Span appTitle = new Span("Natural Language Business Intelligence");
        appTitle.addClassName("brand-wordmark");

        HorizontalLayout leftHeader = new HorizontalLayout(toggle, monogram, appTitle);
        leftHeader.setAlignItems(FlexComponent.Alignment.CENTER);
        leftHeader.setSpacing(true);

        userHeaderArea.setAlignItems(FlexComponent.Alignment.CENTER);
        userHeaderArea.setSpacing(true);

        HorizontalLayout navbar = new HorizontalLayout(leftHeader, userHeaderArea);
        navbar.addClassName("app-navbar");
        navbar.getElement().setAttribute("role", "banner");
        navbar.setWidthFull();
        navbar.setAlignItems(FlexComponent.Alignment.CENTER);
        navbar.setJustifyContentMode(FlexComponent.JustifyContentMode.BETWEEN);

        addToNavbar(navbar);

        drawerContent.addClassName("app-drawer");
        drawerContent.getElement().setAttribute("role", "navigation");
        drawerContent.getElement().setAttribute("aria-label", "Navigasi Utama");
        drawerContent.setPadding(true);
        drawerContent.setSpacing(true);
        addToDrawer(drawerContent);
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        getElement().executeJs(
                "const c = this.shadowRoot && this.shadowRoot.querySelector('[part=\"content\"]');"
                        + "if (c) { c.setAttribute('role', 'main'); }"
        );
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        Optional<User> current = AuthSession.currentUser(userRepository);
        if (current.isEmpty()) {
            event.forwardTo(LoginView.class);
            return;
        }
        rebuildChrome(current.get());
    }

    /**
     * Rebuilds sidebar links and header avatar state (for instance after profile photo updates).
     */
    public void refreshChrome() {
        AuthSession.currentUser(userRepository).ifPresent(this::rebuildChrome);
    }

    private void rebuildChrome(User user) {
        drawerContent.removeAll();

        Span drawerBrandTitle = new Span("NL-BI Studio");
        drawerBrandTitle.addClassName("drawer-brand-title");
        Span drawerSubtitle = new Span("Workspace Analitik");
        drawerSubtitle.addClassName("drawer-section-caption");
        Div drawerBrand = new Div(drawerBrandTitle, drawerSubtitle);
        drawerBrand.addClassName("drawer-brand-box");
        drawerContent.add(drawerBrand);

        SideNav primaryNav = new SideNav("Menu Utama");
        primaryNav.setWidthFull();
        primaryNav.addItem(new SideNavItem("Workspace Analitik", FinanceView.class, navIcon(VaadinIcon.DASHBOARD)));
        primaryNav.addItem(new SideNavItem("Sumber Data", DataSourceView.class, navIcon(VaadinIcon.DATABASE)));
        primaryNav.addItem(new SideNavItem("Profil Saya", ProfileView.class, navIcon(VaadinIcon.USER)));
        drawerContent.add(primaryNav);

        if (user.isAdmin()) {
            SideNav adminNav = new SideNav("Administrasi");
            adminNav.setWidthFull();
            adminNav.addItem(new SideNavItem("Daftar Pengguna", UsersView.class, navIcon(VaadinIcon.USERS)));
            adminNav.addItem(new SideNavItem("Transaksi Pengguna", UserTransactionsView.class, navIcon(VaadinIcon.LIST_UL)));
            adminNav.addItem(new SideNavItem("Analitik NL-BI", BiAdminView.class, navIcon(VaadinIcon.BAR_CHART)));
            drawerContent.add(adminNav);
        }

        userHeaderArea.removeAll();
        Avatar avatar = new Avatar(user.getFullName());
        if (user.getPhotoPath() != null && !user.getPhotoPath().isBlank()) {
            avatar.setImage(user.getPhotoPath());
        }

        Span nameBadge = new Span(user.getFullName() + " (" + user.getRole().name() + ")");
        nameBadge.addClassName("header-user-name");

        HorizontalLayout triggerContent = new HorizontalLayout(avatar, nameBadge);
        triggerContent.setAlignItems(FlexComponent.Alignment.CENTER);
        triggerContent.setSpacing(true);

        MenuBar menuBar = new MenuBar();
        menuBar.addThemeVariants(MenuBarVariant.LUMO_TERTIARY);
        MenuItem rootItem = menuBar.addItem(triggerContent);
        SubMenu subMenu = rootItem.getSubMenu();
        subMenu.addItem("Profil", e -> UI.getCurrent().navigate(ProfileView.class));
        subMenu.addItem("Keluar", e -> {
            AuthSession.logout();
            UI.getCurrent().navigate(LoginView.class);
        });

        userHeaderArea.add(menuBar);
    }

    private static Icon navIcon(VaadinIcon vaadinIcon) {
        Icon icon = vaadinIcon.create();
        icon.getElement().setAttribute("aria-hidden", "true");
        return icon;
    }
}
