package org.delcom.proyek.framework.view;

import com.vaadin.flow.component.page.LoadingIndicatorConfiguration;
import com.vaadin.flow.server.ServiceInitEvent;
import com.vaadin.flow.server.VaadinServiceInitListener;
import org.springframework.stereotype.Component;

/**
 * Configures global responsive Vaadin loading indicator delays for all UI instances.
 */
@Component
public class LoadingIndicatorInitListener implements VaadinServiceInitListener {

    @Override
    public void serviceInit(ServiceInitEvent event) {
        event.getSource().addUIInitListener(uiEvent -> {
            LoadingIndicatorConfiguration conf = uiEvent.getUI().getLoadingIndicatorConfiguration();
            conf.setApplyDefaultTheme(false);
            conf.setFirstDelay(150);
            conf.setSecondDelay(600);
            conf.setThirdDelay(1500);
            uiEvent.getUI().getPage().executeJs(
                    "const markIndicator = () => {"
                            + "  const el = document.querySelector('vaadin-connection-indicator');"
                            + "  if (el) { el.setAttribute('role', 'region'); el.setAttribute('aria-label', 'Status Koneksi'); }"
                            + "};"
                            + "markIndicator();"
                            + "if (document.body) {"
                            + "  new MutationObserver(markIndicator).observe(document.body, { childList: true });"
                            + "}"
            );
        });
    }
}
