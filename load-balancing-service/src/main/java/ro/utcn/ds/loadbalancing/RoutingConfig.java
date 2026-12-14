package ro.utcn.ds.loadbalancing;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class RoutingConfig {
    @Bean
    Declarables topology(@Value("${router.replicas:3}") int replicas) {
        if (replicas < 2 || replicas > 9) throw new IllegalArgumentException("Router needs 2–9 replicas");
        var declarations = new java.util.ArrayList<Declarable>();
        TopicExchange central = new TopicExchange("meter.readings.exchange", true, false);
        DirectExchange centralDlx = new DirectExchange("meter.readings.dlx", true, false);
        DirectExchange assigned = new DirectExchange("meter.ingest.exchange", true, false);
        DirectExchange assignedDlx = new DirectExchange("meter.ingest.dlx", true, false);
        Queue centralQueue = QueueBuilder.durable("meter.readings.queue")
                .withArgument("x-dead-letter-exchange", centralDlx.getName())
                .withArgument("x-dead-letter-routing-key", "dead").build();
        Queue centralDlq = QueueBuilder.durable("meter.readings.dlq").build();
        Queue assignedDlq = QueueBuilder.durable("meter.ingest.dlq").build();
        declarations.addAll(java.util.List.of(central, centralDlx, assigned, assignedDlx, centralQueue,
                centralDlq, assignedDlq,
                BindingBuilder.bind(centralQueue).to(central).with("meter.readings"),
                BindingBuilder.bind(centralDlq).to(centralDlx).with("dead"),
                BindingBuilder.bind(assignedDlq).to(assignedDlx).with("dead")));
        for (int i = 1; i <= replicas; i++) {
            Queue queue = QueueBuilder.durable("ingest.monitoring." + i)
                    .withArgument("x-dead-letter-exchange", assignedDlx.getName())
                    .withArgument("x-dead-letter-routing-key", "dead").build();
            declarations.add(queue);
            declarations.add(BindingBuilder.bind(queue).to(assigned).with("monitoring." + i));
        }
        return new Declarables(declarations);
    }

    @Bean
    SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(ConnectionFactory connection) {
        var factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connection);
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        factory.setPrefetchCount(1);
        factory.setConcurrentConsumers(1);
        factory.setMaxConcurrentConsumers(1);
        return factory;
    }

    @Bean
    org.springframework.amqp.rabbit.core.RabbitTemplate rabbitTemplate(ConnectionFactory connection) {
        var template = new org.springframework.amqp.rabbit.core.RabbitTemplate(connection);
        template.setMandatory(true);
        return template;
    }
}
