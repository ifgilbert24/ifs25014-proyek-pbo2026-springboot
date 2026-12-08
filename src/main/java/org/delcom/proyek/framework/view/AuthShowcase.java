package org.delcom.proyek.framework.view;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;

/**
 * Shared editorial brand showcase panel for authentication screens.
 */
final class AuthShowcase {

    private AuthShowcase() {
    }

    static Div createPanel() {
        Span monogram = new Span("BI");
        monogram.addClassName("brand-monogram");
        monogram.getElement().setAttribute("aria-hidden", "true");

        Span brandLabel = new Span("Natural Language BI");
        brandLabel.addClassName("auth-showcase-brand");

        Div brandRow = new Div(monogram, brandLabel);
        brandRow.addClassName("auth-showcase-brand-row");

        H2 headline = new H2("Ubah pertanyaan bisnis menjadi angka terverifikasi.");
        headline.addClassName("auth-showcase-title");

        Paragraph copy = new Paragraph(
                "Ajukan pertanyaan dalam bahasa Indonesia biasa dan dapatkan jawaban berupa metrik, grafik, serta tabel yang dihitung langsung dari database Anda."
        );
        copy.addClassName("auth-showcase-copy");

        UnorderedList bullets = new UnorderedList(
                new ListItem("0% halusinasi angka via rencana kueri JSON tervalidasi"),
                new ListItem("Dashboard insight live yang diperbarui otomatis"),
                new ListItem("Impor dataset CSV bisnis instan & ekspor laporan")
        );
        bullets.addClassName("auth-showcase-list");

        Div panel = new Div(brandRow, headline, copy, bullets);
        panel.addClassName("auth-showcase");
        return panel;
    }
}
