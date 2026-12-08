package org.delcom.proyek;

import com.vaadin.flow.component.dependency.StyleSheet;
import com.vaadin.flow.component.page.AppShellConfigurator;
import com.vaadin.flow.server.AppShellSettings;
import com.vaadin.flow.server.PWA;
import com.vaadin.flow.theme.aura.Aura;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Spring Boot and Vaadin application entrypoint for Natural Language Business Intelligence.
 */
@SpringBootApplication
@StyleSheet(Aura.STYLESHEET)
@StyleSheet("https://fonts.googleapis.com/css2?family=JetBrains+Mono:wght@400;500&family=Newsreader:opsz,wght@6..72,600;6..72,700&family=Plus+Jakarta+Sans:wght@400;500;600;700;800&display=swap")
@StyleSheet("styles.css")
@PWA(name = "Natural Language Business Intelligence", shortName = "NL-BI", iconPath = "icons/icon.png")
public class App implements AppShellConfigurator {

    @Override
    public void configurePage(AppShellSettings settings) {
        settings.setPageTitle("Natural Language Business Intelligence");
        settings.addMetaTag(
                "description",
                "Aplikasi Natural Language Business Intelligence untuk mencatat arus kas dan bertanya pada data transaksi dengan bahasa sehari-hari."
        );
    }

    /**
     * Loads {@code .env} and starts the Spring Boot application.
     *
     * @param args CLI arguments
     */
    public static void main(String[] args) {
        DotEnv.load();
        SpringApplication.run(App.class, args);
    }
}
