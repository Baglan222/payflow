package kz.portfolio.payflow.audit;

import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class AuditService {

    private final AuditEventRepository repository;

    public AuditService(AuditEventRepository repository) {
        this.repository = repository;
    }

    public void record(UUID actorId, String action, String entityType, Object entityId, String details) {
        repository.save(new AuditEvent(
                actorId,
                action,
                entityType,
                String.valueOf(entityId),
                details.length() <= 500 ? details : details.substring(0, 500)));
    }
}
