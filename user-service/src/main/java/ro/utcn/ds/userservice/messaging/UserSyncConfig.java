package ro.utcn.ds.userservice.messaging;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("messaging")
@EnableRabbit
public class UserSyncConfig {
    @Bean
    RabbitAdmin userSyncRabbitAdmin(ConnectionFactory connection) {
        RabbitAdmin admin = new RabbitAdmin(connection);
        admin.setAutoStartup(false);
        return admin;
    }

    @Bean
    SmartInitializingSingleton declareUserSnapshotQueue(RabbitAdmin userSyncRabbitAdmin) {
        return () -> {
            TopicExchange exchange = new TopicExchange("sync.events", true, false);
            Queue queue = QueueBuilder.durable("sync.user.snapshot-requests").build();
            userSyncRabbitAdmin.declareExchange(exchange);
            userSyncRabbitAdmin.declareQueue(queue);
            userSyncRabbitAdmin.declareBinding(BindingBuilder.bind(queue).to(exchange)
                    .with("user.snapshot.request"));
        };
    }
}
