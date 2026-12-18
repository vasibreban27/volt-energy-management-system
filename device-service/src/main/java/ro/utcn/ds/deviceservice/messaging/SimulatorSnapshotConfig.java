package ro.utcn.ds.deviceservice.messaging;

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
public class SimulatorSnapshotConfig {
    @Bean
    RabbitAdmin snapshotRabbitAdmin(ConnectionFactory connection) {
        RabbitAdmin admin = new RabbitAdmin(connection);
        admin.setAutoStartup(false);
        return admin;
    }

    @Bean
    SmartInitializingSingleton declareSnapshotRequestQueue(RabbitAdmin snapshotRabbitAdmin) {
        return () -> {
            TopicExchange exchange = new TopicExchange("sync.events", true, false);
            Queue queue = QueueBuilder.durable("sync.simulator.snapshot-requests").build();
            snapshotRabbitAdmin.declareExchange(exchange);
            snapshotRabbitAdmin.declareQueue(queue);
            snapshotRabbitAdmin.declareBinding(BindingBuilder.bind(queue).to(exchange)
                    .with("simulator.snapshot.request"));
        };
    }
}
