package sn.senwallet.payments.infrastructure.adapter.in.messaging;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import sn.senwallet.events.ReconciliationEventTypes;
import sn.senwallet.events.inbox.IdempotentInbox;
import sn.senwallet.payments.application.port.out.IssuanceControl;
import tools.jackson.databind.json.JsonMapper;

/** Freezes issuance and withdrawals while a coverage breach is open. */
@Component
public class CoverageListener {

    public static final String QUEUE = "payments.coverage";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final IdempotentInbox inbox;
    private final IssuanceControl issuance;
    private final TransactionTemplate transactions;

    public CoverageListener(
            JdbcClient jdbc,
            IssuanceControl issuance,
            PlatformTransactionManager transactions) {
        this.inbox = new IdempotentInbox(jdbc);
        this.issuance = issuance;
        this.transactions = new TransactionTemplate(transactions);
    }

    @RabbitListener(queues = QUEUE)
    public void onEvent(Message message) {
        var tree = JSON.readTree(new String(message.getBody(), StandardCharsets.UTF_8));
        var eventId = UUID.fromString(tree.path("event_id").asString());
        var type = tree.path("event_type").asString();
        transactions.executeWithoutResult(status -> inbox.claim(eventId, () -> apply(type)));
    }

    private void apply(String type) {
        if (ReconciliationEventTypes.COVERAGE_BREACH.equals(type)) {
            issuance.setFrozen(true);
        } else if (ReconciliationEventTypes.COVERAGE_RESTORED.equals(type)) {
            issuance.setFrozen(false);
        }
    }
}
