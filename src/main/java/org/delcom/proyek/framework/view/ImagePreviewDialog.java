package org.delcom.proyek.framework.view;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;

/**
 * Modal preview dialog with click-to-toggle zoom (1.0x <-> 1.8x) and footer zoom/close controls.
 */
public class ImagePreviewDialog extends Dialog {

    private boolean zoomed = false;

    public ImagePreviewDialog(String titleText, String imageUrl) {
        addClassName("cashflow-modal");
        setWidth("min(760px, 92vw)");
        setCloseOnOutsideClick(true);
        setCloseOnEsc(true);

        Span badge = new Span("Pratinjau");
        badge.addClassName("modal-header-badge");

        Span title = new Span(titleText == null || titleText.isBlank() ? "Bukti Transaksi" : titleText);
        title.addClassName("modal-header-title");

        HorizontalLayout header = new HorizontalLayout(badge, title);
        header.addClassName("cashflow-modal-header");
        header.setWidthFull();
        header.setAlignItems(FlexComponent.Alignment.CENTER);
        getHeader().add(header);

        Image image = new Image(imageUrl, titleText);
        image.addClassName("zoomable-preview-image");
        image.getStyle().set("transform", "scale(1.0)");

        Div container = new Div(image);
        container.addClassName("zoom-preview-container");

        Button zoomOutButton = new Button("Perkecil");
        zoomOutButton.setEnabled(false);

        Button zoomInButton = new Button("Perbesar");
        zoomInButton.addThemeVariants(ButtonVariant.PRIMARY);

        Runnable syncZoom = () -> {
            if (zoomed) {
                image.addClassName("zoomed");
                image.getStyle().set("transform", "scale(1.8)");
                zoomInButton.setEnabled(false);
                zoomOutButton.setEnabled(true);
            } else {
                image.removeClassName("zoomed");
                image.getStyle().set("transform", "scale(1.0)");
                zoomInButton.setEnabled(true);
                zoomOutButton.setEnabled(false);
            }
        };

        image.addClickListener(e -> {
            zoomed = !zoomed;
            syncZoom.run();
        });
        zoomInButton.addClickListener(e -> {
            zoomed = true;
            syncZoom.run();
        });
        zoomOutButton.addClickListener(e -> {
            zoomed = false;
            syncZoom.run();
        });

        Button closeButton = new Button("Tutup", e -> close());
        closeButton.addThemeVariants(ButtonVariant.TERTIARY);

        HorizontalLayout footer = new HorizontalLayout(zoomOutButton, zoomInButton, closeButton);
        footer.addClassName("cashflow-modal-footer");
        footer.setWidthFull();
        footer.setJustifyContentMode(FlexComponent.JustifyContentMode.END);
        getFooter().add(footer);

        add(container);
    }
}
