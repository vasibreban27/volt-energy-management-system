package ro.utcn.ds.simulator.config;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import ro.utcn.ds.simulator.device.SimulatorPartition;

@Configuration(proxyBeanMethods = false)
@EnableRabbit
public class RabbitConfig {
    @Bean("dataConnectionFactory")
    @Primary
    ConnectionFactory dataConnectionFactory(
            @Value("${simulator.broker.data.host}") String host,
            @Value("${simulator.broker.data.port}") int port,
            @Value("${simulator.broker.username}") String username,
            @Value("${simulator.broker.password}") String password) {
        return connection(host, port, username, password);
    }

    @Bean("syncConnectionFactory")
    ConnectionFactory syncConnectionFactory(
            @Value("${simulator.broker.sync.host}") String host,
            @Value("${simulator.broker.sync.port}") int port,
            @Value("${simulator.broker.username}") String username,
            @Value("${simulator.broker.password}") String password) {
        return connection(host, port, username, password);
    }

    private ConnectionFactory connection(String host, int port, String username, String password) {
        CachingConnectionFactory factory = new CachingConnectionFactory(host, port);
        factory.setUsername(username);
        factory.setPassword(password);
        factory.setPublisherConfirmType(CachingConnectionFactory.ConfirmType.CORRELATED);
        factory.setPublisherReturns(true);
        return factory;
    }

    @Bean("dataRabbitTemplate")
    RabbitTemplate dataRabbitTemplate(@Qualifier("dataConnectionFactory") ConnectionFactory connection) {
        RabbitTemplate template = new RabbitTemplate(connection);
        template.setMandatory(true);
        return template;
    }

    @Bean("syncRabbitTemplate")
    RabbitTemplate syncRabbitTemplate(@Qualifier("syncConnectionFactory") ConnectionFactory connection) {
        RabbitTemplate template = new RabbitTemplate(connection);
        template.setMandatory(true);
        return template;
    }

    @Bean("syncRabbitListenerContainerFactory")
    SimpleRabbitListenerContainerFactory syncListener(
            @Qualifier("syncConnectionFactory") ConnectionFactory connection) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connection);
        factory.setDefaultRequeueRejected(false);
        return factory;
    }

    @Bean
    RabbitAdmin syncRabbitAdmin(@Qualifier("syncConnectionFactory") ConnectionFactory connection) {
        RabbitAdmin admin = new RabbitAdmin(connection);
        admin.setAutoStartup(false);
        return admin;
    }

    @Bean
    SmartInitializingSingleton declareDeviceQueue(RabbitAdmin syncRabbitAdmin,
                                                   SimulatorPartition partition) {
        return () -> {
            TopicExchange exchange = new TopicExchange("sync.events", true, false);
            Queue queue = QueueBuilder.durable(partition.queueName()).build();
            syncRabbitAdmin.declareExchange(exchange);
            syncRabbitAdmin.declareQueue(queue);
            syncRabbitAdmin.declareBinding(BindingBuilder.bind(queue).to(exchange).with("device.*"));
        };
    }
}
