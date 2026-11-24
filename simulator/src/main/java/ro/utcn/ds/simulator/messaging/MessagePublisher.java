package ro.utcn.ds.simulator.messaging;

import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
public class MessagePublisher {
    private final RabbitTemplate data;
    private final RabbitTemplate sync;

    public MessagePublisher(@Qualifier("dataRabbitTemplate") RabbitTemplate data,
                            @Qualifier("syncRabbitTemplate") RabbitTemplate sync) {
        this.data = data;
        this.sync = sync;
    }

    public void publishReading(String json) {
        publish(data, "meter.readings.exchange", "meter.readings", json);
    }

    public void requestDeviceSnapshot() {
        publish(sync, "sync.events", "simulator.snapshot.request", "{}");
    }

    private void publish(RabbitTemplate template, String exchange, String routingKey, String json) {
        try {
            CorrelationData confirmation = new CorrelationData(UUID.randomUUID().toString());
            template.convertAndSend(exchange, routingKey, json, confirmation);
            CorrelationData.Confirm result = confirmation.getFuture().get(5, TimeUnit.SECONDS);
            if (!result.isAck() || confirmation.getReturned() != null) {
                throw new IllegalStateException("RabbitMQ did not route the message");
            }
        } catch (Exception exception) {
            throw new IllegalStateException("Could not publish to " + exchange, exception);
        }
    }
}
