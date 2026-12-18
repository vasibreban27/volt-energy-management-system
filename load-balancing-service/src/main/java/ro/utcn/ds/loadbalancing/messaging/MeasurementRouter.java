package ro.utcn.ds.loadbalancing.messaging;

import com.rabbitmq.client.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
public class MeasurementRouter {
    private static final Logger log = LoggerFactory.getLogger(MeasurementRouter.class);
    private final RabbitTemplate rabbit;
    private final JsonMapper mapper;
    private final ReplicaSelector selector;

    public MeasurementRouter(RabbitTemplate rabbit, JsonMapper mapper, @Value("${router.replicas}") int replicas) {
        this.rabbit = rabbit;
        this.mapper = mapper;
        this.selector = new ReplicaSelector(replicas);
    }

    public int replica(UUID deviceId) { return selector.select(deviceId); }

    @RabbitListener(queues = "meter.readings.queue")
    public void route(Message message, Channel channel) throws Exception {
        long tag = message.getMessageProperties().getDeliveryTag();
        String json = new String(message.getBody(), StandardCharsets.UTF_8);
        UUID deviceId;
        try {
            deviceId = UUID.fromString(mapper.readTree(json).path("device_id").asText());
        } catch (Exception malformed) {
            log.warn("Rejected malformed measurement to dead-letter queue: {}", malformed.getMessage());
            channel.basicReject(tag, false);
            return;
        }
        int target = replica(deviceId);
        try {
            CorrelationData confirmation = new CorrelationData(UUID.randomUUID().toString());
            rabbit.convertAndSend("meter.ingest.exchange", "monitoring." + target, json, confirmation);
            var result = confirmation.getFuture().get(5, TimeUnit.SECONDS);
            if (!result.isAck() || confirmation.getReturned() != null)
                throw new IllegalStateException("Destination queue did not confirm the measurement");
            channel.basicAck(tag, false);
            log.info("Routed deviceId={} to ingest.monitoring.{}", deviceId, target);
        } catch (Exception transientFailure) {
            log.warn("Could not route deviceId={} to replica {}: {}", deviceId, target, transientFailure.getMessage());
            channel.basicNack(tag, false, true);
        }
    }
}
