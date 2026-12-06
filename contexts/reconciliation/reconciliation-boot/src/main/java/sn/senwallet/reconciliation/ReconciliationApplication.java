package sn.senwallet.reconciliation;

import java.time.Clock;
import java.time.LocalDate;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.stereotype.Component;
import sn.senwallet.clients.ledger.LedgerClient;
import sn.senwallet.reconciliation.application.port.in.RunReconciliationUseCase;
import sn.senwallet.reconciliation.application.port.out.LedgerReadPort;
import sn.senwallet.reconciliation.application.port.out.ReconEventPort;
import sn.senwallet.reconciliation.application.port.out.ReconciliationStore;
import sn.senwallet.reconciliation.application.port.out.StatementPort;
import sn.senwallet.reconciliation.application.service.ReconciliationService;
import sn.senwallet.reconciliation.domain.model.Source;
import sn.senwallet.reconciliation.infrastructure.adapter.out.outbox.ReconOutboxRelay;

@SpringBootApplication
@EnableScheduling
public class ReconciliationApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReconciliationApplication.class, args);
    }

    @Configuration(proxyBeanMethods = false)
    static class UseCases {

        @Bean
        Clock clock() {
            return Clock.system(java.time.ZoneId.of("Africa/Dakar"));
        }

        @Bean
        RunReconciliationUseCase reconciliation(
                StatementPort statements,
                LedgerReadPort ledger,
                ReconciliationStore store,
                ReconEventPort events,
                Clock clock,
                @Value("${recon.float-minimum:1000000}") long floatMinimum) {
            return new ReconciliationService(statements, ledger, store, events, clock, floatMinimum);
        }

        @Bean
        LedgerClient ledgerClient(
                Environment environment,
                @Qualifier("ledgerAccessToken") Supplier<String> accessToken) {
            var baseUrl = environment.getProperty("recon.ledger.base-url", "http://localhost:8002");
            return new LedgerClient(baseUrl, accessToken);
        }

        @Bean
        OAuth2AuthorizedClientManager authorizedClientManager(
                ClientRegistrationRepository registrations,
                OAuth2AuthorizedClientService clients) {
            var manager = new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, clients);
            manager.setAuthorizedClientProvider(OAuth2AuthorizedClientProviderBuilder.builder()
                    .clientCredentials()
                    .build());
            return manager;
        }

        @Bean(name = "ledgerAccessToken")
        Supplier<String> ledgerAccessToken(OAuth2AuthorizedClientManager clients) {
            return () -> {
                var authorized = clients.authorize(OAuth2AuthorizeRequest
                        .withClientRegistrationId("recon-service")
                        .principal("recon")
                        .build());
                if (authorized == null || authorized.getAccessToken() == null) {
                    throw new IllegalStateException("could not obtain a ledger service token");
                }
                return authorized.getAccessToken().getTokenValue();
            };
        }
    }

    @Component
    @ConditionalOnProperty(name = "recon.jobs.enabled", havingValue = "true", matchIfMissing = true)
    static class Jobs {

        private final RunReconciliationUseCase runs;
        private final Clock clock;

        Jobs(RunReconciliationUseCase runs, Clock clock) {
            this.runs = runs;
            this.clock = clock;
        }

        @Scheduled(fixedDelayString = "${recon.jobs.delay:PT1H}")
        void tick() {
            var date = LocalDate.now(clock);
            for (var source : Source.values()) {
                runs.run(source, date);
            }
        }
    }

    @Component
    @ConditionalOnProperty(name = "recon.outbox.relay-enabled", havingValue = "true", matchIfMissing = true)
    static class RelayJob {

        private final ReconOutboxRelay relay;

        RelayJob(ReconOutboxRelay relay) {
            this.relay = relay;
        }

        @Scheduled(fixedDelayString = "${recon.outbox.delay:1000}")
        void relay() {
            relay.publishBatch();
        }
    }
}
