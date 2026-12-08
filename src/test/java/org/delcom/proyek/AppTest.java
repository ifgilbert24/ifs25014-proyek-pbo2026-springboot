package org.delcom.proyek;

import com.vaadin.flow.server.AppShellSettings;
import org.delcom.proyek.adapter.ai.InMemoryBiPlanner;
import org.delcom.proyek.adapter.ai.OpenAiBiPlanner;
import org.delcom.proyek.adapter.presenter.BiAnswerPresenter;
import org.delcom.proyek.adapter.presenter.FinancePresenter;
import org.delcom.proyek.adapter.storage.FileStorage;
import org.delcom.proyek.config.AppConfig;
import org.delcom.proyek.domain.repository.IBiPlannerService;
import org.delcom.proyek.domain.repository.IFinanceAiService;
import org.delcom.proyek.domain.repository.INlQuestionRepository;
import org.delcom.proyek.domain.repository.IPinnedInsightRepository;
import org.delcom.proyek.domain.repository.ITransactionAnalyticsRepository;
import org.delcom.proyek.domain.repository.ITransactionRepository;
import org.delcom.proyek.domain.repository.IUserRepository;
import org.delcom.proyek.usecase.AuthUseCase;
import org.delcom.proyek.usecase.BiRateLimiter;
import org.delcom.proyek.usecase.CsvImportUseCase;
import org.delcom.proyek.usecase.FinanceAiUseCase;
import org.delcom.proyek.usecase.FinanceUseCase;
import org.delcom.proyek.usecase.NlBiUseCase;
import org.delcom.proyek.usecase.PinnedInsightUseCase;
import org.delcom.proyek.usecase.QueryPlanValidator;
import org.delcom.proyek.usecase.UserUseCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class AppTest {

    @Autowired
    private IUserRepository userRepository;
    @Autowired
    private ITransactionRepository transactionRepository;
    @Autowired
    private ITransactionAnalyticsRepository transactionAnalyticsRepository;
    @Autowired
    private INlQuestionRepository nlQuestionRepository;
    @Autowired
    private IPinnedInsightRepository pinnedInsightRepository;
    @Autowired
    private IFinanceAiService financeAiService;
    @Autowired
    private IBiPlannerService biPlannerService;
    @Autowired
    private AuthUseCase authUseCase;
    @Autowired
    private UserUseCase userUseCase;
    @Autowired
    private FinanceUseCase financeUseCase;
    @Autowired
    private FinanceAiUseCase financeAiUseCase;
    @Autowired
    private NlBiUseCase nlBiUseCase;
    @Autowired
    private PinnedInsightUseCase pinnedInsightUseCase;
    @Autowired
    private CsvImportUseCase csvImportUseCase;
    @Autowired
    private FinancePresenter financePresenter;
    @Autowired
    private BiAnswerPresenter biAnswerPresenter;
    @Autowired
    private QueryPlanValidator queryPlanValidator;
    @Autowired
    private BiRateLimiter biRateLimiter;
    @Autowired
    private FileStorage fileStorage;

    @Test
    void contextLoadsAndSeedsRootAdmin() {
        assertNotNull(userRepository);
        assertNotNull(transactionRepository);
        assertNotNull(transactionAnalyticsRepository);
        assertNotNull(nlQuestionRepository);
        assertNotNull(pinnedInsightRepository);
        assertNotNull(financeAiService);
        assertNotNull(biPlannerService);
        assertNotNull(authUseCase);
        assertNotNull(userUseCase);
        assertNotNull(financeUseCase);
        assertNotNull(financeAiUseCase);
        assertNotNull(nlBiUseCase);
        assertNotNull(pinnedInsightUseCase);
        assertNotNull(csvImportUseCase);
        assertNotNull(financePresenter);
        assertNotNull(biAnswerPresenter);
        assertNotNull(queryPlanValidator);
        assertNotNull(biRateLimiter);
        assertNotNull(fileStorage);
        assertTrue(userRepository.findByUsername("admin").isPresent());
        assertInstanceOf(InMemoryBiPlanner.class, biPlannerService);
    }

    @Test
    void coversAppMainBiPlannerVariantsAndUploadResourceHandlerBranches(@TempDir Path tempDir) {
        new App();
        App.main(new String[]{
                "--spring.main.web-application-type=none",
                "--spring.profiles.active=test",
                "--spring.main.register-shutdown-hook=false",
                "--spring.autoconfigure.exclude="
                        + "com.vaadin.flow.spring.SpringBootAutoConfiguration,"
                        + "com.vaadin.flow.spring.SpringSecurityAutoConfiguration,"
                        + "com.vaadin.flow.spring.VaadinApplicationConfiguration,"
                        + "com.vaadin.flow.spring.VaadinScopesConfig,"
                        + "com.vaadin.flow.spring.VaadinServletConfiguration"
        });

        AppConfig config = new AppConfig();
        assertInstanceOf(OpenAiBiPlanner.class, config.biPlannerService("http://localhost", "key", "model"));
        assertInstanceOf(InMemoryBiPlanner.class, config.biPlannerService(null, "key", "model"));
        assertInstanceOf(InMemoryBiPlanner.class, config.biPlannerService("   ", "key", "model"));
        assertInstanceOf(InMemoryBiPlanner.class, config.biPlannerService("http://localhost", null, "model"));
        assertInstanceOf(InMemoryBiPlanner.class, config.biPlannerService("http://localhost", " ", "model"));
        assertInstanceOf(InMemoryBiPlanner.class, config.biPlannerService("http://localhost", "key", null));
        assertInstanceOf(InMemoryBiPlanner.class, config.biPlannerService("http://localhost", "key", " "));

        ResourceHandlerRegistry registry = mock(ResourceHandlerRegistry.class);
        ResourceHandlerRegistration registration = mock(ResourceHandlerRegistration.class);
        when(registry.addResourceHandler("/uploads/**")).thenReturn(registration);
        when(registration.addResourceLocations(any(String[].class))).thenReturn(registration);

        config.uploadsResourceConfigurer(new FileStorage(tempDir.toString())).addResourceHandlers(registry);
        config.uploadsResourceConfigurer(new FileStorage(tempDir.resolve("nonexistent-dir").toString()))
                .addResourceHandlers(registry);
        verify(registry, org.mockito.Mockito.times(2)).addResourceHandler(anyString());

        AppShellSettings shellSettings = mock(AppShellSettings.class);
        new App().configurePage(shellSettings);
        verify(shellSettings).setPageTitle("Natural Language Business Intelligence");
        verify(shellSettings).addMetaTag(anyString(), anyString());
    }
}
