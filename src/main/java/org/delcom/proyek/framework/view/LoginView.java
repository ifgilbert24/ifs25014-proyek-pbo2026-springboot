package org.delcom.proyek.framework.view;

import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Main;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.progressbar.ProgressBar;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.domain.repository.IUserRepository;
import org.delcom.proyek.framework.auth.AuthSession;
import org.delcom.proyek.usecase.AuthUseCase;

/**
 * Public login view exposing native HTML input IDs ({@code login-username}, {@code login-password})
 * and {@code login-submit} for browser automation.
 */
@Route("login")
@PageTitle("Masuk | Natural Language Business Intelligence")
public class LoginView extends Main implements BeforeEnterObserver {

    private final AuthUseCase authUseCase;
    private final IUserRepository userRepository;

    private final TextField usernameField = new TextField("Username");
    private final PasswordField passwordField = new PasswordField("Password");
    private final Button loginButton = new Button("Masuk ke Akun");
    private final ProgressBar loadingBar = new ProgressBar();

    public LoginView(AuthUseCase authUseCase, IUserRepository userRepository) {
        this.authUseCase = authUseCase;
        this.userRepository = userRepository;

        addClassName("auth-page");

        H1 heading = new H1("Masuk ke Workspace");
        heading.addClassName("auth-title");

        Paragraph subtitle = new Paragraph(
                "Masuk ke workspace analitik untuk bertanya pada data dan memantau metrik bisnis Anda."
        );
        subtitle.addClassName("auth-subtitle");

        usernameField.setWidthFull();
        usernameField.setPlaceholder("Masukkan username");
        usernameField.setPrefixComponent(decorativeIcon(VaadinIcon.USER));
        usernameField.getElement().executeJs("this.inputElement.id = 'login-username'");

        passwordField.setWidthFull();
        passwordField.setPlaceholder("Masukkan password");
        passwordField.setPrefixComponent(decorativeIcon(VaadinIcon.LOCK));
        passwordField.getElement().executeJs("this.inputElement.id = 'login-password'");

        loadingBar.setIndeterminate(true);
        loadingBar.setVisible(false);

        loginButton.setId("login-submit");
        loginButton.setWidthFull();
        loginButton.addClassName("auth-submit-btn");
        loginButton.addThemeVariants(ButtonVariant.PRIMARY);
        loginButton.addClickListener(e -> handleLogin());
        loginButton.addClickShortcut(Key.ENTER);

        Div formFields = new Div(usernameField, passwordField, loadingBar, loginButton);
        formFields.addClassName("auth-form");

        Div divider = new Div();
        divider.addClassName("auth-divider");

        Span promptText = new Span("Belum punya akun? ");
        RouterLink registerLink = new RouterLink("Daftar sekarang", RegisterView.class);
        registerLink.addClassName("auth-inline-link");
        Div footer = new Div(promptText, registerLink);
        footer.addClassName("auth-footer");

        Div formPanel = new Div(heading, subtitle, formFields, divider, footer);
        formPanel.addClassName("auth-form-panel");

        Div splitCard = new Div(AuthShowcase.createPanel(), formPanel);
        splitCard.addClassName("auth-split-card");
        add(splitCard);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        if (AuthSession.currentUser(userRepository).isPresent()) {
            event.forwardTo(FinanceView.class);
        }
    }

    private void handleLogin() {
        loadingBar.setVisible(true);
        loginButton.setEnabled(false);
        try {
            User user = authUseCase.login(usernameField.getValue(), passwordField.getValue());
            AuthSession.login(user);
            Notification.show("Selamat datang, " + user.getFullName(), 2500, Notification.Position.TOP_END)
                    .addThemeVariants(NotificationVariant.SUCCESS);
            UI.getCurrent().navigate(FinanceView.class);
        } catch (ValidationException ex) {
            Notification.show(ex.getMessage(), 3500, Notification.Position.TOP_END)
                    .addThemeVariants(NotificationVariant.ERROR);
        } finally {
            loadingBar.setVisible(false);
            loginButton.setEnabled(true);
        }
    }

    private static Icon decorativeIcon(VaadinIcon vaadinIcon) {
        Icon icon = vaadinIcon.create();
        icon.setSize("16px");
        icon.getElement().setAttribute("aria-hidden", "true");
        return icon;
    }
}
