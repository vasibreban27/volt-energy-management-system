package ro.utcn.ds.deviceservice.messaging;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("messaging")
public class UserSyncConfig {
    @Bean
    SmartInitializingSingleton declareUserEventQueue(RabbitAdmin snapshotRabbitAdmin) {
        return () -> {
            TopicExchange exchange = new TopicExchange("sync.events", true, false);
            DirectExchange deadLetters = new DirectExchange("sync.user.dlx", true, false);
            Queue queue = QueueBuilder.durable("sync.device-service.users")
                    .withArgument("x-dead-letter-exchange", "sync.user.dlx")
                    .withArgument("x-dead-letter-routing-key", "user.rejected")
                    .build();
            Queue rejected = QueueBuilder.durable("sync.device-service.users.dlq").build();
            snapshotRabbitAdmin.declareExchange(exchange);
            snapshotRabbitAdmin.declareExchange(deadLetters);
            snapshotRabbitAdmin.declareQueue(queue);
            snapshotRabbitAdmin.declareQueue(rejected);
            snapshotRabbitAdmin.declareBinding(BindingBuilder.bind(queue).to(exchange).with("user.changed"));
            snapshotRabbitAdmin.declareBinding(BindingBuilder.bind(rejected).to(deadLetters).with("user.rejected"));
        };
    }

    @Bean("userSyncListenerFactory")
    SimpleRabbitListenerContainerFactory userSyncListenerFactory(ConnectionFactory connection) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connection);
        factory.setDefaultRequeueRejected(false);
        return factory;
    }
}
