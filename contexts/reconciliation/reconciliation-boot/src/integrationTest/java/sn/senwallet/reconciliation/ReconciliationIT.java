package sn.senwallet.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.ParseOptions;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;
import sn.senwallet.ledger.LedgerApplication;
import sn.senwallet.payments.PaymentsApplication;
import sn.senwallet.simulators.bank.BankApplication;
import sn.senwallet.simulators.mno.MnoApplication;
import sn.senwallet.testsupport.SenwalletKeycloak;
import sn.senwallet.testsupport.SenwalletPostgres;
import sn.senwallet.testsupport.SenwalletRabbit;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Exercises 10 and 11 against the ledger, the payments freeze and the bank
 * simulator. The thirty-day replay itself is {@code ThirtyDayReplayTest}.
 */
@Timeout(value = 8, unit = TimeUnit.MINUTES)
class ReconciliationIT {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private static final ZoneId DAKAR = ZoneId.of("Africa/Dakar");
    private static final Stack STACK = Stack.boot();

    @BeforeAll
    static void containersAreUp() {
        assertThat(STACK.reconPort()).isPositive();
    }

    @Test
    void specAndControllersDescribeTheSameOperations() {
        var options = new ParseOptions();
        options.setResolve(true);
        var location = Path.of(System.getProperty("senwallet.root"), "contracts", "openapi", "reconciliation.yaml");
        var result = new OpenAPIV3Parser().readLocation(location.toUri().toString(), null, options);
        assertThat(result.getMessages()).as("spec validation messages").isEmpty();
        OpenAPI spec = result.getOpenAPI();
        var documented = new TreeSet<String>();
        spec.getPaths().forEach((path, item) -> item.readOperationsMap().keySet()
                .forEach(verb -> documented.add(verb.name().toUpperCase(Locale.ROOT) + " " + path)));
        var served = new TreeSet<String>();
        var mappings = STACK.recon().getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class);
        mappings.getHandlerMethods().forEach((info, method) -> {
            if (!method.getBeanType().getPackageName().startsWith("sn.senwallet.reconciliation")) {
                return;
            }
            for (var path : info.getPatternValues()) {
                for (var verb : info.getMethodsCondition().getMethods()) {
                    served.add(verb.name() + " " + path);
                }
            }
        });
        assertThat(served).isEqualTo(documented);
    }

    @Test
    void coverageBreachFreezesIssuanceAndStatementFaultsBecomeBreaks() throws Exception {
        var book = openBook();
        postLedger(book, "emit:" + book.walletId(), book.fundingId(), book.walletAccount(), 10_000, "debit", "credit");
        run("coverage");
        awaitFrozen(true);
        assertThat(topup(book, 1_000).body().path("code").asString()).isEqualTo("coverage_breach");
        assertThat(withdraw(book, 1_000).body().path("code").asString()).isEqualTo("coverage_breach");

        postLedger(book, "cover:" + book.walletId(), book.bankAId(), book.fundingId(), 10_000, "debit", "credit");
        run("coverage");
        awaitFrozen(false);

        postLedger(book, "term:" + book.walletId(), book.otherId(), book.bankAId(), 4_000, "debit", "credit");
        run("coverage");
        awaitFrozen(true);

        postLedger(book, "sight:" + book.walletId(), book.bankAId(), book.otherId(), 1_000, "debit", "credit");
        run("coverage");
        awaitFrozen(false);
        var resumed = topup(book, 1_000);
        assertThat(resumed.body().path("code").asString()).isNotEqualTo("coverage_breach");
        assertThat(resumed.status()).isIn(201, 202);

        var before = ledgerCount();
        postLedger(book, "keep", book.bankAId(), book.fundingId(), 5_000, "debit", "credit");
        postLedger(book, "drop", book.bankAId(), book.fundingId(), 7_000, "debit", "credit");
        creditBank("keep", 5_000);
        creditBank("drop", 7_000);
        fault("missing_statement_line");
        var missing = run("bank-a");
        assertThat(missing.path("breaks")).anySatisfy(node -> {
            assertThat(node.path("kind").asString()).isEqualTo("missing_in_statement");
            assertThat(node.path("external_id").asString()).isEqualTo("drop");
            assertThat(node.path("disposition").asString()).isEqualTo("suspense");
        });
        assertThat(ledgerCount()).isEqualTo(before + 2);

        postLedger(book, "bad", book.bankAId(), book.fundingId(), 7_000, "debit", "credit");
        creditBank("bad", 7_000);
        fault("wrong_amount");
        var wrong = run("bank-a");
        assertThat(wrong.path("breaks")).anySatisfy(node -> {
            assertThat(node.path("kind").asString()).isEqualTo("amount_mismatch");
            assertThat(node.path("rail_id").asString()).isEqualTo("bad");
        });
        assertThat(ledgerCount()).isEqualTo(before + 3);
    }

    private static Book openBook() throws Exception {
        var ledgerId = id(postLedger("/ledgers", """
                {"name":"it-%s","environment":"test"}
                """.formatted(UUID.randomUUID())));
        var walletId = UUID.randomUUID();
        var walletAccount = id(postLedger("/ledger_accounts", account(ledgerId, "wallet", "credit")));
        var fee = id(postLedger("/ledger_accounts", account(ledgerId, "fees", "credit")));
        var funding = id(postLedger("/ledger_accounts", account(ledgerId, "funding", "debit")));
        var phone = "+22177" + String.format("%06d", Math.floorMod(walletId.hashCode(), 1_000_000));
        STACK.payments().getBean(RabbitTemplate.class).convertAndSend("wallet", "wallet.created", """
                {"event_id":"%s","event_type":"wallet.created","occurred_at":"2026-11-18T12:00:00Z","trace_id":null,"aggregate_id":"%s","version":1,"payload":{"wallet_id":"%s","customer_id":"%s","ledger_id":"%s","ledger_account_id":"%s","pispi_alias":"%s","phone":"%s","tier":"N1","holding_cap":4000000,"fee_account_id":"%s"}}
                """.formatted(UUID.randomUUID(), walletId, walletId, UUID.randomUUID(), ledgerId, walletAccount,
                "alias-" + walletId, phone, fee));
        awaitRails();
        var rails = rails();
        return new Book(ledgerId, walletId.toString(), phone, walletAccount, funding, rails.bankA(), rails.other());
    }

    private static void postLedger(
            Book book, String externalId, String debit, String credit, long amount, String debitSide, String creditSide)
            throws Exception {
        var response = postLedger("/ledger_transactions", """
                {"ledger_id":"%s","external_id":"%s","status":"posted","currency":"XOF","entries":[{"account_id":"%s","direction":"%s","amount":%d},{"account_id":"%s","direction":"%s","amount":%d}]}
                """.formatted(book.ledgerId(), externalId, debit, debitSide, amount, credit, creditSide, amount));
        assertThat(response.status()).as(response.raw()).isIn(200, 201);
    }

    private static JsonNode run(String source) throws Exception {
        var response = send(STACK.reconBase() + "/reconciliation-runs", "POST", """
                {"source":"%s","date":"%s"}
                """.formatted(source, LocalDate.now(DAKAR)), SenwalletKeycloak.reconToken());
        assertThat(response.status()).as(response.raw()).isEqualTo(200);
        return response.body();
    }

    private static Reply topup(Book book, long amount) throws Exception {
        return send(STACK.paymentsBase() + "/topups", "POST", payment(book, amount), SenwalletKeycloak.customerToken(),
                UUID.randomUUID());
    }

    private static Reply withdraw(Book book, long amount) throws Exception {
        return send(STACK.paymentsBase() + "/withdrawals", "POST", payment(book, amount),
                SenwalletKeycloak.customerToken(), UUID.randomUUID());
    }

    private static String payment(Book book, long amount) {
        return """
                {"wallet_id":"%s","provider":"wave","amount":%d,"currency":"XOF","phone":"%s"}
                """.formatted(book.walletId(), amount, book.phone());
    }

    private static void creditBank(String reference, long amount) throws Exception {
        var response = send(STACK.bankBase() + "/control/credit", "POST", """
                {"account":"cantonnement","reference":"%s","amount":%d,"currency":"XOF"}
                """.formatted(reference, amount), null, null);
        assertThat(response.status()).as(response.raw()).isEqualTo(201);
    }

    private static void fault(String mode) throws Exception {
        var response = send(STACK.bankBase() + "/control/faults", "POST", """
                {"operation":"statements","mode":"%s","probability":1.0,"delay_ms":0,"count":1}
                """.formatted(mode), null, null);
        assertThat(response.status()).as(response.raw()).isEqualTo(201);
    }

    private static void awaitFrozen(boolean frozen) throws Exception {
        var deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        while (System.nanoTime() < deadline) {
            if (frozen() == frozen) {
                return;
            }
            Thread.sleep(100);
        }
        assertThat(frozen()).isEqualTo(frozen);
    }

    private static void awaitRails() throws Exception {
        var deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        while (System.nanoTime() < deadline) {
            if (rails().bankA() != null) {
                return;
            }
            Thread.sleep(100);
        }
        assertThat(rails().bankA()).isNotNull();
    }

    private static boolean frozen() throws SQLException {
        try (var connection = payments();
                var statement = connection.prepareStatement("select issuance_frozen from platform_controls");
                var rows = statement.executeQuery()) {
            return rows.next() && rows.getBoolean(1);
        }
    }

    private static Rails rails() throws SQLException {
        try (var connection = payments();
                var statement = connection.prepareStatement(
                        "select bank_a_sight_id, coverage_other_id from platform_accounts");
                var rows = statement.executeQuery()) {
            if (!rows.next()) {
                return new Rails(null, null);
            }
            return new Rails(rows.getString(1), rows.getString(2));
        }
    }

    private static long ledgerCount() throws SQLException {
        try (var connection = DriverManager.getConnection(
                SenwalletPostgres.jdbcUrl(SenwalletPostgres.LEDGER_DATABASE),
                SenwalletPostgres.LEDGER_APP,
                SenwalletPostgres.LEDGER_APP_PASSWORD);
                var statement = connection.prepareStatement("select count(*) from ledger_transactions");
                var rows = statement.executeQuery()) {
            rows.next();
            return rows.getLong(1);
        }
    }

    private static java.sql.Connection payments() throws SQLException {
        return DriverManager.getConnection(
                SenwalletPostgres.jdbcUrl(SenwalletPostgres.PAYMENTS_DATABASE),
                SenwalletPostgres.PAYMENTS_APP,
                SenwalletPostgres.PAYMENTS_APP_PASSWORD);
    }

    private static String account(String ledgerId, String name, String normal) {
        return """
                {"ledger_id":"%s","name":"%s","normal_balance":"%s","currency":"XOF"}
                """.formatted(ledgerId, name, normal);
    }

    private static Reply postLedger(String path, String body) throws Exception {
        return send(STACK.ledgerBase() + path, "POST", body, SenwalletKeycloak.serviceToken(), null);
    }

    private static String id(Reply response) {
        assertThat(response.status()).as(response.raw()).isIn(200, 201);
        return response.body().path("id").asString();
    }

    private static Reply send(String url, String method, String body, String token) throws Exception {
        return send(url, method, body, token, null);
    }

    private static Reply send(String url, String method, String body, String token, UUID idempotency) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json");
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (idempotency != null) {
            request.header("Idempotency-Key", idempotency.toString());
        }
        request.method(method, HttpRequest.BodyPublishers.ofString(body));
        try {
            var response = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
            var raw = response.body() == null ? "" : response.body();
            var tree = raw.isBlank() ? JSON.missingNode() : JSON.readTree(raw);
            return new Reply(response.statusCode(), tree, raw);
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(failure);
        }
    }

    private record Book(
            String ledgerId,
            String walletId,
            String phone,
            String walletAccount,
            String fundingId,
            String bankAId,
            String otherId) {
    }

    private record Rails(String bankA, String other) {
    }

    private record Reply(int status, JsonNode body, String raw) {
    }

    private record Stack(
            ConfigurableApplicationContext payments,
            ConfigurableApplicationContext recon,
            int paymentsPort,
            int reconPort,
            int ledgerPort,
            int bankPort) {

        String paymentsBase() {
            return "http://localhost:" + paymentsPort;
        }

        String reconBase() {
            return "http://localhost:" + reconPort;
        }

        String ledgerBase() {
            return "http://localhost:" + ledgerPort;
        }

        String bankBase() {
            return "http://localhost:" + bankPort;
        }

        static Stack boot() {
            var s3 = new GenericContainer<>(DockerImageName.parse("adobe/s3mock:4.9.1"))
                    .withExposedPorts(9090)
                    .withEnv("initialBuckets", "statements");
            s3.start();
            var endpoint = "http://" + s3.getHost() + ":" + s3.getMappedPort(9090);
            var ledgerPort = freePort();
            var paymentsPort = freePort();
            var reconPort = freePort();
            var bankPort = freePort();
            var wavePort = freePort();
            start(LedgerApplication.class, service("ledger", ledgerPort, SenwalletPostgres.ledgerProperties(),
                    SenwalletKeycloak.ledgerProperties(), Map.of(
                            "spring.flyway.locations", "classpath:db/migration",
                            "ledger.outbox.relay-enabled", "false",
                            "ledger.drift.enabled", "false")));
            start(MnoApplication.class, simulator("sim-wave", wavePort, "wave"));
            var bank = new HashMap<String, Object>();
            bank.putAll(simulator("sim-bank", bankPort, null));
            bank.put("simulator.bank-name", "bank-a");
            bank.put("simulator.minio.endpoint", endpoint);
            bank.put("simulator.minio.access-key", "s3mock");
            bank.put("simulator.minio.secret-key", "s3mock");
            bank.put("simulator.minio.bucket", "statements");
            bank.put("simulator.minio.region", "us-east-1");
            start(BankApplication.class, bank);
            var payments = start(PaymentsApplication.class, service("payments", paymentsPort,
                    SenwalletPostgres.paymentsProperties(), SenwalletKeycloak.paymentsProperties(), Map.of(
                            "spring.flyway.locations", "classpath:db/payments",
                            "payments.ledger.base-url", "http://localhost:" + ledgerPort,
                            "payments.rails.wave-url", "http://localhost:" + wavePort,
                            "payments.rails.timeout", "5s",
                            "payments.workers.delay", "600000")));
            var reconExtra = new HashMap<String, String>();
            reconExtra.put("spring.flyway.locations", "classpath:db/recon");
            reconExtra.put("recon.ledger.base-url", "http://localhost:" + ledgerPort);
            reconExtra.put("recon.bank-a-url", "http://localhost:" + bankPort);
            reconExtra.put("recon.bank-b-url", "http://localhost:" + bankPort);
            reconExtra.put("recon.wave-url", "http://localhost:" + wavePort);
            reconExtra.put("recon.orange-url", "http://localhost:" + wavePort);
            reconExtra.put("recon.pispi-url", "http://localhost:" + wavePort);
            reconExtra.put("recon.jobs.enabled", "false");
            reconExtra.put("recon.outbox.delay", "100");
            reconExtra.put("recon.s3.endpoint", endpoint);
            reconExtra.put("recon.s3.access-key", "s3mock");
            reconExtra.put("recon.s3.secret-key", "s3mock");
            reconExtra.put("recon.s3.bucket", "statements");
            reconExtra.put("recon.s3.region", "us-east-1");
            var recon = start(ReconciliationApplication.class, service("reconciliation", reconPort,
                    SenwalletPostgres.reconProperties(), SenwalletKeycloak.reconProperties(), reconExtra));
            return new Stack(payments, recon, paymentsPort, reconPort, ledgerPort, bankPort);
        }

        private static ConfigurableApplicationContext start(Class<?> type, Map<String, Object> properties) {
            return new SpringApplicationBuilder(type)
                    .initializers(context -> context.getEnvironment().getPropertySources()
                            .addFirst(new MapPropertySource("it", properties)))
                    .run();
        }

        private static Map<String, Object> service(
                String name,
                int port,
                Map<String, String> datasource,
                Map<String, String> security,
                Map<String, String> extra) {
            var properties = base(name, port);
            properties.putAll(datasource);
            properties.putAll(security);
            properties.put("spring.rabbitmq.host", SenwalletRabbit.host());
            properties.put("spring.rabbitmq.port", Integer.toString(SenwalletRabbit.port()));
            properties.put("spring.rabbitmq.username", SenwalletRabbit.USER);
            properties.put("spring.rabbitmq.password", SenwalletRabbit.PASSWORD);
            properties.put("spring.rabbitmq.publisher-confirm-type", "correlated");
            properties.putAll(extra);
            return properties;
        }

        private static Map<String, Object> simulator(String name, int port, String provider) {
            var properties = base(name, port);
            properties.put("spring.flyway.enabled", "false");
            properties.put("spring.autoconfigure.exclude", String.join(",",
                    "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
                    "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration",
                    "org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration",
                    "org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration",
                    "org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration",
                    "org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration",
                    "org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration",
                    "org.springframework.boot.security.autoconfigure.actuate.web.servlet.ManagementWebSecurityAutoConfiguration",
                    "org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerAutoConfiguration",
                    "org.springframework.boot.security.oauth2.server.resource.autoconfigure.web.OAuth2ResourceServerWebSecurityAutoConfiguration",
                    "org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientAutoConfiguration"));
            if (provider != null) {
                properties.put("simulator.provider", provider);
            }
            return properties;
        }

        private static Map<String, Object> base(String name, int port) {
            var properties = new HashMap<String, Object>();
            properties.put("spring.application.name", name);
            properties.put("server.port", Integer.toString(port));
            properties.put("spring.jmx.enabled", "false");
            return properties;
        }

        private static int freePort() {
            try (var socket = new ServerSocket(0)) {
                return socket.getLocalPort();
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }
}
