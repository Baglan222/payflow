package kz.portfolio.payflow.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class OutboxService {

    private final OutboxEventRepository repository;
    private final ObjectMapper objectMapper;

    public OutboxService(OutboxEventRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public void enqueueTransfer(UUID transferId, String eventType, Map<String, Object> payload) {
        try {
            repository.save(new OutboxEvent(
                    "TRANSFER",
                    transferId.toString(),
                    eventType,
                    objectMapper.writeValueAsString(payload)));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Не удалось сериализовать outbox-событие", exception);
        }
    }
}
