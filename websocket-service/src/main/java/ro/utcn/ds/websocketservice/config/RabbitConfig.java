package ro.utcn.ds.websocketservice.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class RabbitConfig {
    @Bean
    DirectExchange alertsExchange() {
        return new DirectExchange("alerts.exchange", true, false);
    }

    @Bean
    Queue websocketAlertQueue() {
        return QueueBuilder.durable("alerts.websocket.queue")
                .withArgument("x-dead-letter-exchange", "alerts.dlx")
                .withArgument("x-dead-letter-routing-key", "dead")
                .build();
    }

    @Bean
    Binding websocketAlertBinding(Queue websocketAlertQueue, DirectExchange alertsExchange) {
        return BindingBuilder.bind(websocketAlertQueue).to(alertsExchange).with("overconsumption");
    }

    @Bean
    DirectExchange alertsDeadLetterExchange() {
        return new DirectExchange("alerts.dlx", true, false);
    }

    @Bean
    Queue alertsDeadLetterQueue() {
        return QueueBuilder.durable("alerts.websocket.dlq").build();
    }

    @Bean
    Binding alertsDeadLetterBinding(Queue alertsDeadLetterQueue,
                                    DirectExchange alertsDeadLetterExchange) {
        return BindingBuilder.bind(alertsDeadLetterQueue).to(alertsDeadLetterExchange).with("dead");
    }

    @Bean
    DirectExchange supportExchange() {
        return new DirectExchange("support.events", true, false);
    }

    @Bean
    Queue supportQueue() {
        return QueueBuilder.durable("support.websocket.queue")
                .withArgument("x-dead-letter-exchange", "support.dlx")
                .withArgument("x-dead-letter-routing-key", "dead")
                .build();
    }

    @Bean
    Binding supportBinding(Queue supportQueue, DirectExchange supportExchange) {
        return BindingBuilder.bind(supportQueue).to(supportExchange).with("support.reply");
    }

    @Bean
    DirectExchange supportDeadLetterExchange() {
        return new DirectExchange("support.dlx", true, false);
    }

    @Bean
    Queue supportDeadLetterQueue() {
        return QueueBuilder.durable("support.websocket.dlq").build();
    }

    @Bean
    Binding supportDeadLetterBinding(Queue supportDeadLetterQueue, DirectExchange supportDeadLetterExchange) {
        return BindingBuilder.bind(supportDeadLetterQueue).to(supportDeadLetterExchange).with("dead");
    }
}
