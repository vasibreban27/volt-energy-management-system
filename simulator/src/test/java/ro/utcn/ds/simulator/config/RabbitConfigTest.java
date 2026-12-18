package ro.utcn.ds.simulator.config;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import ro.utcn.ds.simulator.device.SimulatorPartition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class RabbitConfigTest {
    @Test
    void declaresDedicatedEventQueueForEachSimulatorInstance() {
        RabbitAdmin admin = mock(RabbitAdmin.class);
        new RabbitConfig().declareDeviceQueue(admin, new SimulatorPartition(1, 3))
                .afterSingletonsInstantiated();

        var queue = org.mockito.ArgumentCaptor.forClass(Queue.class);
        var binding = org.mockito.ArgumentCaptor.forClass(Binding.class);
        verify(admin).declareQueue(queue.capture());
        verify(admin).declareBinding(binding.capture());
        assertEquals("sync.simulator.devices.1", queue.getValue().getName());
        assertEquals("sync.simulator.devices.1", binding.getValue().getDestination());
        assertEquals("device.*", binding.getValue().getRoutingKey());
    }
}
