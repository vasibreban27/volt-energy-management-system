package ro.utcn.ds.loadbalancing.messaging;

import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MeasurementRouterTest {
    @Test
    void stableDeviceRoutingCoversThreeQueues() {
        var router = new MeasurementRouter(mock(RabbitTemplate.class), new JsonMapper(), 3);
        var destinations = new HashSet<Integer>();
        for (int i = 0; i < 100; i++) {
            UUID id = UUID.nameUUIDFromBytes(("device-" + i).getBytes(StandardCharsets.UTF_8));
            int replica = router.replica(id);
            assertEquals(replica, router.replica(id));
            assertTrue(replica >= 1 && replica <= 3);
            destinations.add(replica);
        }
        assertEquals(3, destinations.size());
    }

    @Test
    void centralMessageIsAcknowledgedOnlyAfterDestinationConfirmation() throws Exception {
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        Channel channel = mock(Channel.class);
        var router = new MeasurementRouter(rabbit, new JsonMapper(), 3);
        UUID device = UUID.randomUUID();
        doAnswer(call -> {
            CorrelationData correlation = call.getArgument(3);
            correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).convertAndSend(eq("meter.ingest.exchange"), eq("monitoring." + router.replica(device)),
                any(String.class), any(CorrelationData.class));
        router.route(message("{\"device_id\":\"" + device + "\"}", 7), channel);
        verify(channel).basicAck(7, false);
        verify(channel, never()).basicNack(anyLong(), anyBoolean(), anyBoolean());
    }

    @Test
    void invalidPayloadGoesToDlqAndPublishFailureIsRequeued() throws Exception {
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        Channel channel = mock(Channel.class);
        var router = new MeasurementRouter(rabbit, new JsonMapper(), 3);
        router.route(message("not-json", 8), channel);
        verify(channel).basicReject(8, false);
        reset(channel);
        doThrow(new IllegalStateException("broker unavailable")).when(rabbit)
                .convertAndSend(anyString(), anyString(), any(String.class), any(CorrelationData.class));
        router.route(message("{\"device_id\":\"" + UUID.randomUUID() + "\"}", 9), channel);
        verify(channel).basicNack(9, false, true);
        verify(channel, never()).basicAck(anyLong(), anyBoolean());
    }

    private Message message(String body, long tag) {
        MessageProperties properties = new MessageProperties();
        properties.setDeliveryTag(tag);
        return new Message(body.getBytes(StandardCharsets.UTF_8), properties);
    }
}
