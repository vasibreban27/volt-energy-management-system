package ro.utcn.ds.monitoringservice.config;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.*;

class IngestQueueTest {

    @ParameterizedTest
    @ValueSource(strings = {"ingest.monitoring.1", "ingest.monitoring.3", "ingest.monitoring.12"})
    void acceptsRouterPartitions(String queue) {
        assertThat(RabbitMQConfig.requireIngestQueue(queue)).isEqualTo(queue);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"meter.readings.queue", "ingest.monitoring.0", "ingest.monitoring.x", "ingest.monitoring."})
    void rejectsMissingQueuesAndTheCentralQueue(String queue) {
        assertThatThrownBy(() -> RabbitMQConfig.requireIngestQueue(queue))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("INGEST_QUEUE");
    }
}
