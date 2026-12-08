package org.delcom.proyek.framework.view;

import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Main;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.ErrorParameter;
import com.vaadin.flow.router.HasErrorParameter;
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.router.PageTitle;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Accessible 404 fallback view with semantic main landmark, H1 heading, and navigation links.
 */
@PageTitle("Halaman Tidak Ditemukan | Natural Language Business Intelligence")
public class NotFoundView extends Main implements HasErrorParameter<NotFoundException> {

    private final Paragraph message = new Paragraph(
            "Halaman yang Anda cari tidak tersedia atau telah dipindahkan."
    );

    public NotFoundView() {
        addClassName("auth-page");

        H1 heading = new H1("Halaman Tidak Ditemukan");
        heading.addClassName("auth-title");

        message.addClassName("auth-subtitle");

        Anchor workspaceLink = new Anchor("", "Kembali ke Workspace");
        workspaceLink.addClassName("auth-inline-link");
        workspaceLink.getElement().setAttribute("router-link", "");

        Anchor loginLink = new Anchor("login", "Halaman Masuk");
        loginLink.addClassName("auth-inline-link");
        loginLink.getElement().setAttribute("router-link", "");

        HorizontalLayout links = new HorizontalLayout(workspaceLink, loginLink);
        links.setAlignItems(FlexComponent.Alignment.CENTER);
        links.setSpacing(true);

        Div card = new Div(heading, message, links);
        card.addClassName("auth-card");

        Div shell = new Div(card);
        shell.addClassName("auth-shell");
        add(shell);
    }

    @Override
    public int setErrorParameter(BeforeEnterEvent event, ErrorParameter<NotFoundException> parameter) {
        return HttpServletResponse.SC_NOT_FOUND;
    }
}
