package ro.utcn.ds.loadbalancing.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Makes a mismatch between {@code MONITORING_REPLICAS} and the running monitoring replicas visible.
 *
 * <p>A partition without a consumer means readings pile up and hourly totals stay incomplete.
 * A consumer on a partition beyond {@code MONITORING_REPLICAS} means a monitoring replica receives
 * nothing because the router does not know about it.
 */
@Component
public class PartitionMonitor {
    private static final Logger log = LoggerFactory.getLogger(PartitionMonitor.class);
    /** Partitions above the configured count that are inspected for unexpected consumers. */
    private static final int EXTRA_PARTITIONS_CHECKED = 3;

    private final AmqpAdmin admin;
    private final int replicas;

    public PartitionMonitor(AmqpAdmin admin, @Value("${router.replicas}") int replicas) {
        this.admin = admin;
        this.replicas = replicas;
    }

    @Scheduled(initialDelayString = "${router.partition-check.initial-delay:PT90S}",
            fixedDelayString = "${router.partition-check.interval:PT60S}")
    public void check() {
        List<String> problems = inspect();
        problems.forEach(log::warn);
    }

    /** Returns one message per detected problem; empty when partitions and consumers agree. */
    List<String> inspect() {
        List<String> problems = new ArrayList<>();
        try {
            for (int partition = 1; partition <= replicas; partition++) {
                QueueInformation queue = admin.getQueueInfo(queueName(partition));
                if (queue == null) {
                    problems.add("Partition queue " + queueName(partition) + " does not exist");
                } else if (queue.getConsumerCount() == 0) {
                    problems.add("Partition queue " + queueName(partition) + " has no consumer; "
                            + queue.getMessageCount() + " readings are waiting. Start monitoring replica "
                            + partition + " or lower MONITORING_REPLICAS.");
                }
            }
            for (int partition = replicas + 1; partition <= replicas + EXTRA_PARTITIONS_CHECKED; partition++) {
                QueueInformation queue = admin.getQueueInfo(queueName(partition));
                if (queue != null && queue.getConsumerCount() > 0) {
                    problems.add("Monitoring replica " + partition + " consumes " + queueName(partition)
                            + " but the router only routes to " + replicas
                            + " partitions. Set the same MONITORING_REPLICAS for both services.");
                }
            }
        } catch (RuntimeException brokerUnavailable) {
            problems.add("Could not inspect partition queues: " + brokerUnavailable.getMessage());
        }
        return problems;
    }

    static String queueName(int partition) { return "ingest.monitoring." + partition; }
}
