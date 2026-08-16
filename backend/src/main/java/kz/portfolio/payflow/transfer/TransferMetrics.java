package kz.portfolio.payflow.transfer;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class TransferMetrics {

    private final Counter completed;
    private final Counter review;
    private final Counter rejected;

    public TransferMetrics(MeterRegistry registry) {
        completed = Counter.builder("payflow.transfers")
                .description("Number of transfers by final or review status")
                .tag("status", "completed")
                .register(registry);
        review = Counter.builder("payflow.transfers")
                .tag("status", "pending_review")
                .register(registry);
        rejected = Counter.builder("payflow.transfers")
                .tag("status", "rejected")
                .register(registry);
    }

    public void completed() { completed.increment(); }
    public void review() { review.increment(); }
    public void rejected() { rejected.increment(); }
}
