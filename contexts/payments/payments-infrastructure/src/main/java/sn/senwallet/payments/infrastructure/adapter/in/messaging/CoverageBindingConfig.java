package sn.senwallet.payments.infrastructure.adapter.in.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import sn.senwallet.events.ReconciliationEventTypes;

@Configuration(proxyBeanMethods = false)
public class CoverageBindingConfig {

    @Bean
    TopicExchange reconciliationExchange() {
        return new TopicExchange(ReconciliationEventTypes.EXCHANGE, true, false);
    }

    @Bean
    Queue paymentsCoverageQueue() {
        return new Queue(CoverageListener.QUEUE, true);
    }

    @Bean
    Binding paymentsCoverageBinding(Queue paymentsCoverageQueue, TopicExchange reconciliationExchange) {
        return BindingBuilder.bind(paymentsCoverageQueue).to(reconciliationExchange).with("coverage.#");
    }
}
