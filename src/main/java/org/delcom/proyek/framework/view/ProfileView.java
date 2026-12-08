package org.delcom.proyek.framework.view;

import com.vaadin.flow.component.avatar.Avatar;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.progressbar.ProgressBar;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.streams.InMemoryUploadHandler;
import com.vaadin.flow.server.streams.UploadHandler;
import org.delcom.proyek.adapter.storage.FileStorage;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.exception.DomainException;
import org.delcom.proyek.domain.repository.IUserRepository;
import org.delcom.proyek.framework.auth.AuthSession;
import org.delcom.proyek.usecase.UserUseCase;

/**
 * Protected profile page allowing users to update full name, password, and profile photo.
 */
@Route(value = "profile", layout = MainLayout.class)
@PageTitle("Profil Saya | Natural Language Business Intelligence")
public class ProfileView extends VerticalLayout implements BeforeEnterObserver {

    private final UserUseCase userUseCase;
    private final FileStorage fileStorage;
    private final IUserRepository userRepository;

    private User currentUser;

    private final Avatar avatar = new Avatar();
    private final Image photoPreview = new Image();
    private final Span usernameLabel = new Span();
    private final TextField fullNameField = new TextField("Nama Lengkap");
    private final PasswordField newPasswordField = new PasswordField("Password Baru (opsional)");
    private final ProgressBar loadingBar = new ProgressBar();
    private final Button saveButton = new Button("Simpan Profil");

    public ProfileView(UserUseCase userUseCase, FileStorage fileStorage, IUserRepository userRepository) {
        this.userUseCase = userUseCase;
        this.fileStorage = fileStorage;
        this.userRepository = userRepository;

        addClassName("workspace-shell");
        setPadding(false);
        setSpacing(false);
        setMaxWidth("720px");

        H1 heading = new H1("Profil Pengguna");
        heading.addClassName("page-title");

        Paragraph subtitle = new Paragraph("Perbarui nama tampilan, foto profil, dan kata sandi akun Anda.");
        subtitle.addClassName("page-subtitle");

        avatar.setWidth("64px");
        avatar.setHeight("64px");

        photoPreview.setWidth("64px");
        photoPreview.setHeight("64px");
        photoPreview.getStyle()
                .set("border-radius", "50%")
                .set("object-fit", "cover")
                .set("cursor", "pointer");
        photoPreview.setVisible(false);
        photoPreview.addClickListener(e -> {
            if (currentUser != null && currentUser.getPhotoPath() != null) {
                new ImagePreviewDialog("Foto Profil: " + currentUser.getFullName(), currentUser.getPhotoPath()).open();
            }
        });

        HorizontalLayout identityRow = new HorizontalLayout(avatar, photoPreview, usernameLabel);
        identityRow.setAlignItems(FlexComponent.Alignment.CENTER);
        identityRow.setSpacing(true);

        loadingBar.setIndeterminate(true);
        loadingBar.setVisible(false);

        InMemoryUploadHandler uploadHandler = UploadHandler.inMemory((metadata, data) ->
                getUI().ifPresent(ui -> ui.access(() -> {
                    loadingBar.setVisible(true);
                    try {
                        String path = fileStorage.save(metadata.fileName(), data);
                        currentUser = userUseCase.updatePhoto(currentUser.getId(), path);
                        applyUser(currentUser);
                        refreshMainLayout();
                        showSuccess("Foto profil berhasil diperbarui.");
                    } catch (DomainException ex) {
                        showError(ex.getMessage());
                    } finally {
                        loadingBar.setVisible(false);
                    }
                }))
        );

        Upload photoUpload = new Upload(uploadHandler);
        photoUpload.setAcceptedFileTypes("image/png", "image/jpeg", "image/webp", ".png", ".jpg", ".jpeg", ".webp");
        photoUpload.setMaxFiles(1);
        photoUpload.setMaxFileSize(5 * 1024 * 1024);
        photoUpload.setWidthFull();
        photoUpload.addFileRejectedListener(ev -> showError(ev.getErrorMessage()));

        fullNameField.setWidthFull();
        newPasswordField.setWidthFull();
        newPasswordField.setPlaceholder("Kosongkan jika tidak ingin mengubah password");

        saveButton.addThemeVariants(ButtonVariant.PRIMARY);
        saveButton.addClickListener(e -> handleSave());

        PageCard card = new PageCard();
        card.add(identityRow, photoUpload, fullNameField, newPasswordField, loadingBar, saveButton);

        add(heading, subtitle, card);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        AuthSession.currentUser(userRepository).ifPresent(user -> {
            this.currentUser = user;
            applyUser(user);
        });
    }

    private void applyUser(User user) {
        usernameLabel.setText("@" + user.getUsername() + " (" + user.getRole().name() + ")");
        fullNameField.setValue(user.getFullName());
        avatar.setName(user.getFullName());
        if (user.getPhotoPath() != null && !user.getPhotoPath().isBlank()) {
            avatar.setVisible(false);
            photoPreview.setSrc(user.getPhotoPath());
            photoPreview.setAlt("Foto profil " + user.getFullName());
            photoPreview.setVisible(true);
        } else {
            photoPreview.setVisible(false);
            avatar.setVisible(true);
        }
    }

    private void handleSave() {
        loadingBar.setVisible(true);
        saveButton.setEnabled(false);
        try {
            currentUser = userUseCase.updateProfile(
                    currentUser.getId(),
                    fullNameField.getValue(),
                    newPasswordField.getValue()
            );
            newPasswordField.clear();
            applyUser(currentUser);
            refreshMainLayout();
            showSuccess("Profil berhasil disimpan.");
        } catch (DomainException ex) {
            showError(ex.getMessage());
        } finally {
            loadingBar.setVisible(false);
            saveButton.setEnabled(true);
        }
    }

    private void refreshMainLayout() {
        getParent().ifPresent(parent -> {
            if (parent instanceof MainLayout layout) {
                layout.refreshChrome();
            }
        });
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
