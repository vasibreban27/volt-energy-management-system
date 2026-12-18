package ro.utcn.ds.monitoringservice.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("messaging")
@EnableRabbit
public class RabbitMQConfig {
    @Bean("dataConnectionFactory")
    @Primary
    ConnectionFactory dataConnectionFactory(
            @Value("${app.brokers.data.host}") String host,
            @Value("${app.brokers.data.port}") int port,
            @Value("${app.brokers.username}") String user,
            @Value("${app.brokers.password}") String pass) {
        CachingConnectionFactory factory = connect(host, port, user, pass);
        factory.setPublisherConfirmType(CachingConnectionFactory.ConfirmType.CORRELATED);
        factory.setPublisherReturns(true);
        return factory;
    }
    @Bean("syncConnectionFactory")
    ConnectionFactory syncConnectionFactory(
            @Value("${app.brokers.sync.host}") String host,
            @Value("${app.brokers.sync.port}") int port,
            @Value("${app.brokers.username}") String user,
            @Value("${app.brokers.password}") String pass) {
        return connect(host, port, user, pass);
    }
    private CachingConnectionFactory connect(String host, int port, String user, String pass) {
        CachingConnectionFactory factory = new CachingConnectionFactory(host, port);
        factory.setUsername(user);
        factory.setPassword(pass);
        return factory;
    }
    @Bean("alertRabbitTemplate")
    RabbitTemplate alertRabbitTemplate(@Qualifier("dataConnectionFactory") ConnectionFactory connection) {
        RabbitTemplate template = new RabbitTemplate(connection);
        template.setMandatory(true);
        return template;
    }
    @Bean("dataRabbitListenerContainerFactory")
    SimpleRabbitListenerContainerFactory dataListener(@Qualifier("dataConnectionFactory") ConnectionFactory connection) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connection);
        factory.setDefaultRequeueRejected(false); // failures route to the declared dead-letter queue
        return factory;
    }
    @Bean("syncRabbitListenerContainerFactory")
    SimpleRabbitListenerContainerFactory syncListener(@Qualifier("syncConnectionFactory") ConnectionFactory connection) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connection);
        factory.setDefaultRequeueRejected(false);
        return factory;
    }
    @Bean("dataRabbitAdmin")
    RabbitAdmin dataAdmin(@Qualifier("dataConnectionFactory") ConnectionFactory connection) {
        RabbitAdmin admin = new RabbitAdmin(connection);
        admin.setAutoStartup(false); // do not declare sync queues on the data broker
        return admin;
    }
    @Bean("syncRabbitAdmin")
    RabbitAdmin syncAdmin(@Qualifier("syncConnectionFactory") ConnectionFactory connection) {
        RabbitAdmin admin = new RabbitAdmin(connection);
        admin.setAutoStartup(false);
        return admin;
    }
    /** Pattern of the partition queues filled by load-balancing-service. */
    static final java.util.regex.Pattern INGEST_QUEUE = java.util.regex.Pattern.compile("ingest\\.monitoring\\.([1-9][0-9]?)");

    /**
     * Fails fast when INGEST_QUEUE is missing or does not name a router partition. Previously a
     * replica without INGEST_QUEUE silently consumed the central queue and competed with the router.
     */
    static String requireIngestQueue(String queue) {
        if (queue == null || !INGEST_QUEUE.matcher(queue).matches()) {
            throw new IllegalStateException("INGEST_QUEUE must be ingest.monitoring.<n> (1-based partition), got '"
                    + queue + "'");
        }
        return queue;
    }

    @Bean
    SmartInitializingSingleton declareBrokerTopology(@Qualifier("dataRabbitAdmin") RabbitAdmin dataAdmin,
                                                        @Qualifier("syncRabbitAdmin") RabbitAdmin syncAdmin,
                                                        @Value("${app.ingest.queue}") String ingestQueueName) {
        String partitionQueue = requireIngestQueue(ingestQueueName);
        return () -> {
            // Declare this replica's partition queue with the same arguments as the router, so the
            // queue exists (and buffers readings) even if the replica starts before the router.
            DirectExchange ingestExchange = new DirectExchange("meter.ingest.exchange", true, false);
            DirectExchange ingestDlx = new DirectExchange("meter.ingest.dlx", true, false);
            Queue ingestQueue = QueueBuilder.durable(partitionQueue)
                    .withArgument("x-dead-letter-exchange", ingestDlx.getName())
                    .withArgument("x-dead-letter-routing-key", "dead")
                    .build();
            dataAdmin.declareExchange(ingestExchange);
            dataAdmin.declareExchange(ingestDlx);
            dataAdmin.declareQueue(ingestQueue);
            dataAdmin.declareBinding(BindingBuilder.bind(ingestQueue).to(ingestExchange)
                    .with(partitionQueue.substring("ingest.".length())));

            TopicExchange readingExchange = new TopicExchange("meter.readings.exchange", true, false);
            DirectExchange readingsDlx = new DirectExchange("meter.readings.dlx", true, false);
            Queue readingsDlq = QueueBuilder.durable("meter.readings.dlq").build();
            Queue readingQueue = QueueBuilder.durable("meter.readings.queue")
                    .withArgument("x-dead-letter-exchange", "meter.readings.dlx")
                    .withArgument("x-dead-letter-routing-key", "dead")
                    .build();
            dataAdmin.declareExchange(readingExchange);
            dataAdmin.declareExchange(readingsDlx);
            dataAdmin.declareQueue(readingsDlq);
            dataAdmin.declareBinding(BindingBuilder.bind(readingsDlq).to(readingsDlx).with("dead"));
            dataAdmin.declareQueue(readingQueue);
            dataAdmin.declareBinding(BindingBuilder.bind(readingQueue).to(readingExchange).with("meter.readings"));
            dataAdmin.declareExchange(new DirectExchange("alerts.exchange", true, false));

            TopicExchange syncExchange = new TopicExchange("sync.events", true, false);
            DirectExchange syncDlx = new DirectExchange("sync.events.dlx", true, false);
            Queue syncDlq = QueueBuilder.durable("sync.monitoring-service.dlq").build();
            Queue syncQueue = QueueBuilder.durable("sync.monitoring-service")
                    .withArgument("x-dead-letter-exchange", "sync.events.dlx")
                    .withArgument("x-dead-letter-routing-key", "dead")
                    .build();
            syncAdmin.declareExchange(syncExchange);
            syncAdmin.declareExchange(syncDlx);
            syncAdmin.declareQueue(syncDlq);
            syncAdmin.declareBinding(BindingBuilder.bind(syncDlq).to(syncDlx).with("dead"));
            syncAdmin.declareQueue(syncQueue);
            syncAdmin.declareBinding(BindingBuilder.bind(syncQueue).to(syncExchange).with("device.*"));
        };
    }
}
