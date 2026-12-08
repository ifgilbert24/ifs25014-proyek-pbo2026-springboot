package org.delcom.proyek.framework.view;

import com.vaadin.flow.component.orderedlayout.VerticalLayout;

/**
 * Styled container card for main page sections and auth views.
 */
public class PageCard extends VerticalLayout {

    public PageCard() {
        addClassName("page-card");
        setPadding(true);
        setSpacing(true);
        setWidthFull();
    }
}
