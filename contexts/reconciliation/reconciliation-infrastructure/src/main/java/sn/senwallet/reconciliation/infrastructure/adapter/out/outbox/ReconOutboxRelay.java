package sn.senwallet.reconciliation.infrastructure.adapter.out.outbox;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import sn.senwallet.events.ReconciliationEventTypes;

@Component
public class ReconOutboxRelay {

    private final JdbcClient jdbc;
    private final RabbitTemplate rabbit;
    private final AmqpAdmin admin;
    private final TransactionTemplate tx;
    private final TopicExchange exchange = new TopicExchange(ReconciliationEventTypes.EXCHANGE, true, false);

    public ReconOutboxRelay(
            JdbcClient jdbc,
            RabbitTemplate rabbit,
            AmqpAdmin admin,
            PlatformTransactionManager transactions) {
        this.jdbc = jdbc;
        this.rabbit = rabbit;
        this.admin = admin;
        this.tx = new TransactionTemplate(transactions);
    }

    public int publishBatch() {
        Integer count = tx.execute(status -> {
            var rows = jdbc.sql("""
                    SELECT id, event_id, event_type, payload::text AS body
                    FROM outbox
                    WHERE published_at IS NULL
                    ORDER BY id
                    LIMIT 100
                    FOR UPDATE SKIP LOCKED
                    """)
                    .query((rs, row) -> new Row(
                            rs.getLong("id"),
                            rs.getObject("event_id", UUID.class),
                            rs.getString("event_type"),
                            rs.getString("body")))
                    .list();
            if (rows.isEmpty()) {
                return 0;
            }
            admin.declareExchange(exchange);
            rabbit.invoke(operations -> {
                for (var row : rows) {
                    var message = MessageBuilder.withBody(row.body().getBytes(StandardCharsets.UTF_8))
                            .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                            .setMessageId(row.eventId().toString())
                            .setType(row.eventType())
                            .build();
                    operations.send(ReconciliationEventTypes.EXCHANGE, row.eventType(), message);
                }
                operations.waitForConfirmsOrDie(5_000);
                return null;
            });
            jdbc.sql("UPDATE outbox SET published_at = now() WHERE id IN (:ids)")
                    .param("ids", rows.stream().map(Row::id).toList())
                    .update();
            return rows.size();
        });
        return count == null ? 0 : count;
    }

    private record Row(long id, UUID eventId, String eventType, String body) {
    }
}
