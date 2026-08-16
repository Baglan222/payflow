package kz.portfolio.payflow.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "payflow.kafka.enabled", havingValue = "true")
public class TransferNotificationConsumer {

    private static final Logger log = LoggerFactory.getLogger(TransferNotificationConsumer.class);

    @KafkaListener(topics = "${payflow.kafka.topic}")
    void handle(String payload) {
        log.info("Notification projection received transfer event: {}", payload);
    }
}
