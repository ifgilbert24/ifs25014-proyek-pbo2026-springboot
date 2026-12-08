package org.delcom.proyek.framework.view;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.page.LoadingIndicatorConfiguration;
import com.vaadin.flow.server.ServiceInitEvent;
import com.vaadin.flow.server.VaadinServiceInitListener;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

/**
 * Configures global responsive Vaadin loading indicator delays, accessible boot shell HTML,
 * and non-blocking stylesheet loading for all UI instances.
 */
@Component
public class LoadingIndicatorInitListener implements VaadinServiceInitListener {

    private static final String BOOT_SHELL_ID = "nlbi-boot-shell";
    private static final String ATTR_HREF = "href";
    private static final String REL_STYLESHEET = "stylesheet";

    private static final String BOOT_CSS = """
            .nlbi-boot-shell{min-height:100dvh;display:flex;align-items:center;justify-content:center;padding:1.5rem;background:#F7F6F2;color:#111827;font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif;box-sizing:border-box}
            .nlbi-boot-card{width:100%;max-width:540px;background:#FFFFFF;border:1px solid #E4E1DA;border-radius:12px;padding:2rem;box-shadow:0 12px 32px rgba(20,25,31,0.06);box-sizing:border-box}
            .nlbi-boot-brand{display:flex;align-items:center;gap:0.65rem;margin-bottom:0.85rem}
            .nlbi-boot-monogram{display:inline-flex;align-items:center;justify-content:center;width:28px;height:28px;border-radius:7px;background:#0F766E;color:#FFFFFF;font-weight:800;font-size:0.78rem;letter-spacing:0.03em}
            .nlbi-boot-brand-name{font-weight:700;font-size:0.95rem;color:#111827}
            .nlbi-boot-title{font-family:Georgia,"Times New Roman",serif;font-weight:700;font-size:1.55rem;line-height:1.2;margin:0 0 0.5rem 0;color:#111827}
            .nlbi-boot-subtitle{margin:0;color:#525B68;font-size:1rem;line-height:1.6}
            """;

    @Override
    public void serviceInit(ServiceInitEvent event) {
        event.addIndexHtmlRequestListener(response -> customizeIndexHtml(response.getDocument()));
        event.getSource().addUIInitListener(uiEvent -> configureUi(uiEvent.getUI()));
    }

    private static void customizeIndexHtml(Document doc) {
        Element html = doc.selectFirst("html");
        if (html != null) {
            html.attr("lang", "id");
        }
        if (doc.title().isBlank()) {
            doc.title("Natural Language Business Intelligence");
        }
        if (doc.head().selectFirst("meta[name=description]") == null) {
            doc.head().appendElement("meta")
                    .attr("name", "description")
                    .attr("content", "Aplikasi Natural Language Business Intelligence untuk mencatat arus kas dan bertanya pada data transaksi dengan bahasa sehari-hari.");
        }
        makeStylesheetsNonBlocking(doc);
        if (doc.head().getElementById("nlbi-boot-style") == null) {
            doc.head().appendElement("style")
                    .attr("id", "nlbi-boot-style")
                    .appendText(BOOT_CSS);
        }
        injectBootShell(doc);
    }

    private static void makeStylesheetsNonBlocking(Document doc) {
        for (Element link : doc.head().select("link[rel=" + REL_STYLESHEET + "]")) {
            String href = link.attr(ATTR_HREF);
            if (!href.isBlank()) {
                link.before(new Element("link")
                        .attr("rel", "preload")
                        .attr("as", "style")
                        .attr(ATTR_HREF, href));
                link.attr("media", "print");
                link.attr("onload", "this.onload=null;this.media='all'");
                Element noscript = new Element("noscript");
                noscript.appendChild(new Element("link")
                        .attr("rel", REL_STYLESHEET)
                        .attr(ATTR_HREF, href));
                doc.head().appendChild(noscript);
            }
        }
    }

    private static void injectBootShell(Document doc) {
        Element outlet = doc.getElementById("outlet");
        if (outlet == null || doc.getElementById(BOOT_SHELL_ID) != null) {
            return;
        }
        Element bootMain = outlet.prependElement("main")
                .attr("id", BOOT_SHELL_ID)
                .addClass(BOOT_SHELL_ID);
        Element card = bootMain.appendElement("div").addClass("nlbi-boot-card");
        Element brand = card.appendElement("div").addClass("nlbi-boot-brand");
        brand.appendElement("span")
                .addClass("nlbi-boot-monogram")
                .attr("aria-hidden", "true")
                .text("BI");
        brand.appendElement("span")
                .addClass("nlbi-boot-brand-name")
                .text("Natural Language BI");
        card.appendElement("h1")
                .addClass("nlbi-boot-title")
                .text("Natural Language Business Intelligence");
        card.appendElement("p")
                .addClass("nlbi-boot-subtitle")
                .text("Ajukan pertanyaan dalam bahasa Indonesia biasa dan dapatkan jawaban berupa metrik, grafik, serta tabel yang dihitung langsung dari database Anda.");
    }

    private static void configureUi(UI ui) {
        LoadingIndicatorConfiguration conf = ui.getLoadingIndicatorConfiguration();
        conf.setApplyDefaultTheme(false);
        conf.setFirstDelay(150);
        conf.setSecondDelay(600);
        conf.setThirdDelay(1500);
        ui.getPage().executeJs(
                "document.querySelectorAll('link[rel=\"stylesheet\"][media=\"print\"]').forEach(l => { l.media = 'all'; });"
                        + "const boot = document.getElementById('" + BOOT_SHELL_ID + "');"
                        + "if (boot) { boot.remove(); }"
                        + "const markIndicator = () => {"
                        + "  const el = document.querySelector('vaadin-connection-indicator');"
                        + "  if (el) { el.setAttribute('role', 'region'); el.setAttribute('aria-label', 'Status Koneksi'); }"
                        + "};"
                        + "markIndicator();"
                        + "if (document.body) {"
                        + "  new MutationObserver(markIndicator).observe(document.body, { childList: true });"
                        + "}"
        );
    }
}
