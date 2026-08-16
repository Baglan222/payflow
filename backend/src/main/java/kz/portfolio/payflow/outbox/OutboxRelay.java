package kz.portfolio.payflow.outbox;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "payflow.kafka.enabled", havingValue = "true")
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxEventRepository repository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String topic;
    private final int batchSize;

    public OutboxRelay(
            OutboxEventRepository repository,
            KafkaTemplate<String, String> kafkaTemplate,
            @Value("${payflow.kafka.topic}") String topic,
            @Value("${payflow.kafka.batch-size}") int batchSize) {
        this.repository = repository;
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${payflow.kafka.relay-delay-ms}")
    @Transactional
    public void publishPending() {
        List<OutboxEvent> events = repository.findBatchForUpdate(
                OutboxStatus.PENDING, PageRequest.of(0, batchSize));
        for (OutboxEvent event : events) {
            try {
                kafkaTemplate.send(topic, event.getAggregateId(), event.getPayload())
                        .get(Duration.ofSeconds(10).toMillis(), TimeUnit.MILLISECONDS);
                event.published();
            } catch (Exception exception) {
                event.failed(exception);
                log.warn("Could not publish outbox event {} (attempt {})", event.getId(), event.getAttempts(), exception);
            }
        }
    }
}
