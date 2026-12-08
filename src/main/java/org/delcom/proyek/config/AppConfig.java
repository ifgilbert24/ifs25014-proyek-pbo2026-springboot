package org.delcom.proyek.config;

import org.delcom.proyek.adapter.ai.InMemoryBiPlanner;
import org.delcom.proyek.adapter.ai.OpenAiBiPlanner;
import org.delcom.proyek.adapter.ai.OpenAiFinanceService;
import org.delcom.proyek.adapter.presenter.BiAnswerPresenter;
import org.delcom.proyek.adapter.presenter.FinancePresenter;
import org.delcom.proyek.adapter.repository.JdbcNlQuestionRepository;
import org.delcom.proyek.adapter.repository.JdbcPinnedInsightRepository;
import org.delcom.proyek.adapter.repository.JdbcTransactionAnalyticsRepository;
import org.delcom.proyek.adapter.repository.JdbcTransactionRepository;
import org.delcom.proyek.adapter.repository.JdbcUserRepository;
import org.delcom.proyek.adapter.repository.SchemaInitializer;
import org.delcom.proyek.adapter.storage.FileStorage;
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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import javax.sql.DataSource;
import java.time.Clock;
import java.time.ZoneId;

/**
 * Spring Composition Root wiring domain ports, JDBC/AI/storage adapters, and use cases.
 */
@Configuration
public class AppConfig {

    @Bean
    public IUserRepository userRepository(DataSource dataSource) {
        SchemaInitializer.initialize(dataSource);
        return new JdbcUserRepository(dataSource);
    }

    @Bean
    public ITransactionRepository transactionRepository(DataSource dataSource) {
        return new JdbcTransactionRepository(dataSource);
    }

    @Bean
    public ITransactionAnalyticsRepository transactionAnalyticsRepository(DataSource dataSource) {
        return new JdbcTransactionAnalyticsRepository(dataSource);
    }

    @Bean
    public INlQuestionRepository nlQuestionRepository(DataSource dataSource) {
        return new JdbcNlQuestionRepository(dataSource);
    }

    @Bean
    public IPinnedInsightRepository pinnedInsightRepository(DataSource dataSource) {
        return new JdbcPinnedInsightRepository(dataSource);
    }

    @Bean
    public IFinanceAiService financeAiService(
            @Value("${app.openai.endpoint:}") String endpoint,
            @Value("${app.openai.key:}") String apiKey,
            @Value("${app.openai.model:}") String model
    ) {
        return new OpenAiFinanceService(endpoint, apiKey, model);
    }

    @Bean
    public IBiPlannerService biPlannerService(
            @Value("${app.openai.endpoint:}") String endpoint,
            @Value("${app.openai.key:}") String apiKey,
            @Value("${app.openai.model:}") String model
    ) {
        boolean configured = endpoint != null && !endpoint.isBlank()
                && apiKey != null && !apiKey.isBlank()
                && model != null && !model.isBlank();
        return configured ? new OpenAiBiPlanner(endpoint, apiKey, model) : new InMemoryBiPlanner();
    }

    @Bean
    public AuthUseCase authUseCase(IUserRepository userRepository) {
        return new AuthUseCase(userRepository);
    }

    @Bean
    public UserUseCase userUseCase(IUserRepository userRepository) {
        return new UserUseCase(userRepository);
    }

    @Bean
    public FinanceUseCase financeUseCase(ITransactionRepository transactionRepository) {
        return new FinanceUseCase(transactionRepository);
    }

    @Bean
    public FinanceAiUseCase financeAiUseCase(IFinanceAiService financeAiService, FinanceUseCase financeUseCase) {
        return new FinanceAiUseCase(financeAiService, financeUseCase);
    }

    @Bean
    public FinancePresenter financePresenter() {
        return new FinancePresenter();
    }

    @Bean
    public BiAnswerPresenter biAnswerPresenter(FinancePresenter financePresenter) {
        return new BiAnswerPresenter(financePresenter);
    }

    @Bean
    public QueryPlanValidator queryPlanValidator() {
        return new QueryPlanValidator();
    }

    @Bean
    public BiRateLimiter biRateLimiter(
            @Value("${app.bi.rate-limit-per-minute:20}") int rateLimitPerMinute
    ) {
        return new BiRateLimiter(rateLimitPerMinute);
    }

    @Bean
    public NlBiUseCase nlBiUseCase(
            IBiPlannerService biPlannerService,
            QueryPlanValidator queryPlanValidator,
            ITransactionAnalyticsRepository transactionAnalyticsRepository,
            INlQuestionRepository nlQuestionRepository,
            BiAnswerPresenter biAnswerPresenter,
            BiRateLimiter biRateLimiter,
            @Value("${app.bi.timezone:Asia/Jakarta}") String timezone
    ) {
        return new NlBiUseCase(
                biPlannerService,
                queryPlanValidator,
                transactionAnalyticsRepository,
                nlQuestionRepository,
                biAnswerPresenter,
                biRateLimiter,
                Clock.system(ZoneId.of(timezone))
        );
    }

    @Bean
    public PinnedInsightUseCase pinnedInsightUseCase(
            IPinnedInsightRepository pinnedInsightRepository,
            NlBiUseCase nlBiUseCase,
            QueryPlanValidator queryPlanValidator,
            @Value("${app.bi.timezone:Asia/Jakarta}") String timezone
    ) {
        return new PinnedInsightUseCase(
                pinnedInsightRepository,
                nlBiUseCase,
                queryPlanValidator,
                Clock.system(ZoneId.of(timezone))
        );
    }

    @Bean
    public CsvImportUseCase csvImportUseCase(
            ITransactionRepository transactionRepository,
            @Value("${app.bi.timezone:Asia/Jakarta}") String timezone
    ) {
        return new CsvImportUseCase(transactionRepository, Clock.system(ZoneId.of(timezone)));
    }

    @Bean
    public FileStorage fileStorage(@Value("${app.upload-dir:uploads}") String uploadDir) {
        return new FileStorage(uploadDir);
    }

    @Bean
    public ApplicationRunner seedRootAdmin(
            AuthUseCase authUseCase,
            @Value("${app.root-username:admin}") String rootUsername,
            @Value("${app.root-password:admin}") String rootPassword
    ) {
        return args -> authUseCase.ensureRootAdmin(rootUsername, rootPassword);
    }

    @Bean
    public WebMvcConfigurer uploadsResourceConfigurer(FileStorage fileStorage) {
        return new WebMvcConfigurer() {
            @Override
            public void addResourceHandlers(ResourceHandlerRegistry registry) {
                String uri = fileStorage.getRootDir().toUri().toString();
                String location = uri.endsWith("/") ? uri : uri + "/";
                registry.addResourceHandler("/uploads/**")
                        .addResourceLocations(location);
            }
        };
    }
}
