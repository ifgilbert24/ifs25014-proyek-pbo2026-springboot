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
import org.delcom.proyek.domain.exception.ValidationException;
import org.delcom.proyek.domain.repository.IUserRepository;
import org.delcom.proyek.framework.auth.AuthSession;
import org.delcom.proyek.usecase.AuthUseCase;

/**
 * Public account registration view for Natural Language Business Intelligence.
 */
@Route("register")
@PageTitle("Daftar | Natural Language Business Intelligence")
public class RegisterView extends Main implements BeforeEnterObserver {

    private final AuthUseCase authUseCase;
    private final IUserRepository userRepository;

    private final TextField fullNameField = new TextField("Nama Lengkap");
    private final TextField usernameField = new TextField("Username");
    private final PasswordField passwordField = new PasswordField("Password");
    private final PasswordField confirmPasswordField = new PasswordField("Konfirmasi Password");
    private final Button registerButton = new Button("Buat Akun");
    private final ProgressBar loadingBar = new ProgressBar();

    public RegisterView(AuthUseCase authUseCase, IUserRepository userRepository) {
        this.authUseCase = authUseCase;
        this.userRepository = userRepository;

        addClassName("auth-page");

        H1 heading = new H1("Buat Akun Workspace");
        heading.addClassName("auth-title");

        Paragraph subtitle = new Paragraph(
                "Buat akun workspace untuk mengimpor dataset bisnis dan menganalisis data dalam bahasa alami."
        );
        subtitle.addClassName("auth-subtitle");

        fullNameField.setWidthFull();
        fullNameField.setPlaceholder("Nama lengkap Anda");

        usernameField.setWidthFull();
        usernameField.setPlaceholder("Minimal 3 karakter");
        usernameField.setPrefixComponent(decorativeIcon(VaadinIcon.USER));

        passwordField.setWidthFull();
        passwordField.setPlaceholder("Minimal 4 karakter");
        passwordField.setPrefixComponent(decorativeIcon(VaadinIcon.LOCK));

        confirmPasswordField.setWidthFull();
        confirmPasswordField.setPlaceholder("Ulangi password");
        confirmPasswordField.setPrefixComponent(decorativeIcon(VaadinIcon.LOCK));

        loadingBar.setIndeterminate(true);
        loadingBar.setVisible(false);

        registerButton.setWidthFull();
        registerButton.addClassName("auth-submit-btn");
        registerButton.addThemeVariants(ButtonVariant.PRIMARY);
        registerButton.addClickListener(e -> handleRegister());
        registerButton.addClickShortcut(Key.ENTER);

        Div formFields = new Div(
                fullNameField,
                usernameField,
                passwordField,
                confirmPasswordField,
                loadingBar,
                registerButton
        );
        formFields.addClassName("auth-form");

        Div divider = new Div();
        divider.addClassName("auth-divider");

        Span promptText = new Span("Sudah punya akun? ");
        RouterLink loginLink = new RouterLink("Masuk di sini", LoginView.class);
        loginLink.addClassName("auth-inline-link");
        Div footer = new Div(promptText, loginLink);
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

    private void handleRegister() {
        loadingBar.setVisible(true);
        registerButton.setEnabled(false);
        try {
            String password = passwordField.getValue();
            String confirm = confirmPasswordField.getValue();
            if (!password.equals(confirm)) {
                throw new ValidationException("Konfirmasi password tidak cocok.");
            }
            authUseCase.register(usernameField.getValue(), password, fullNameField.getValue());
            Notification.show("Registrasi berhasil! Silakan masuk.", 3000, Notification.Position.TOP_END)
                    .addThemeVariants(NotificationVariant.SUCCESS);
            UI.getCurrent().navigate(LoginView.class);
        } catch (ValidationException ex) {
            Notification.show(ex.getMessage(), 3500, Notification.Position.TOP_END)
                    .addThemeVariants(NotificationVariant.ERROR);
        } finally {
            loadingBar.setVisible(false);
            registerButton.setEnabled(true);
        }
    }

    private static Icon decorativeIcon(VaadinIcon vaadinIcon) {
        Icon icon = vaadinIcon.create();
        icon.setSize("16px");
        icon.getElement().setAttribute("aria-hidden", "true");
        return icon;
    }
}
