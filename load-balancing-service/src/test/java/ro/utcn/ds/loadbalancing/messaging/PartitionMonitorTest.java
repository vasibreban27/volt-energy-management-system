package ro.utcn.ds.loadbalancing.messaging;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.QueueInformation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class PartitionMonitorTest {

    @Test
    void reportsNothingWhenEveryPartitionHasAConsumer() {
        AmqpAdmin admin = mock(AmqpAdmin.class);
        for (int i = 1; i <= 3; i++) {
            when(admin.getQueueInfo("ingest.monitoring." + i)).thenReturn(new QueueInformation("ingest.monitoring." + i, 0, 1));
        }
        assertThat(new PartitionMonitor(admin, 3).inspect()).isEmpty();
    }

    @Test
    void reportsPartitionsWithoutConsumersAndConsumersTheRouterDoesNotKnow() {
        AmqpAdmin admin = mock(AmqpAdmin.class);
        when(admin.getQueueInfo("ingest.monitoring.1")).thenReturn(new QueueInformation("ingest.monitoring.1", 0, 1));
        when(admin.getQueueInfo("ingest.monitoring.2")).thenReturn(new QueueInformation("ingest.monitoring.2", 42, 0));
        when(admin.getQueueInfo("ingest.monitoring.3")).thenReturn(new QueueInformation("ingest.monitoring.3", 0, 1));
        assertThat(new PartitionMonitor(admin, 2).inspect())
                .hasSize(2)
                .anySatisfy(problem -> assertThat(problem).contains("ingest.monitoring.2", "no consumer", "42"))
                .anySatisfy(problem -> assertThat(problem).contains("Monitoring replica 3", "MONITORING_REPLICAS"));
    }

    @Test
    void reportsAnUnreachableBrokerInsteadOfThrowing() {
        AmqpAdmin admin = mock(AmqpAdmin.class);
        when(admin.getQueueInfo(anyString())).thenThrow(new IllegalStateException("connection refused"));
        assertThat(new PartitionMonitor(admin, 3).inspect()).singleElement().asString().contains("connection refused");
    }
}
