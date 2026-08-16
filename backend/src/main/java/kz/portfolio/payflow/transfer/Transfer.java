package kz.portfolio.payflow.transfer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import kz.portfolio.payflow.account.Account;
import kz.portfolio.payflow.account.Currency;
import kz.portfolio.payflow.common.ConflictException;

@Entity
@Table(name = "transfers")
public class Transfer {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_account_id", nullable = false)
    private Account sourceAccount;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "destination_account_id", nullable = false)
    private Account destinationAccount;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 3)
    private Currency currency;

    @Column(length = 140)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TransferStatus status;

    @Column(name = "idempotency_key", nullable = false, length = 100)
    private String idempotencyKey;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Column(name = "risk_reason", length = 250)
    private String riskReason;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    protected Transfer() {
    }

    public Transfer(
            Account sourceAccount,
            Account destinationAccount,
            BigDecimal amount,
            Currency currency,
            String description,
            String idempotencyKey,
            String requestHash) {
        this.sourceAccount = sourceAccount;
        this.destinationAccount = destinationAccount;
        this.amount = amount;
        this.currency = currency;
        this.description = description;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (status == null) {
            status = TransferStatus.PENDING_REVIEW;
        }
    }

    public void flagForReview(String reason) {
        status = TransferStatus.PENDING_REVIEW;
        riskReason = reason;
    }

    public void complete(UUID reviewerId) {
        if (status == TransferStatus.COMPLETED || status == TransferStatus.REJECTED) {
            throw new ConflictException("TRANSFER_FINALIZED", "Перевод уже завершён");
        }
        status = TransferStatus.COMPLETED;
        completedAt = Instant.now();
        if (reviewerId != null) {
            reviewedBy = reviewerId;
            reviewedAt = completedAt;
        }
    }

    public void reject(UUID reviewerId, String reason) {
        if (status != TransferStatus.PENDING_REVIEW) {
            throw new ConflictException("TRANSFER_NOT_REVIEWABLE", "Перевод нельзя отклонить в текущем статусе");
        }
        status = TransferStatus.REJECTED;
        reviewedBy = reviewerId;
        reviewedAt = Instant.now();
        riskReason = reason;
    }

    public UUID getId() { return id; }
    public Account getSourceAccount() { return sourceAccount; }
    public Account getDestinationAccount() { return destinationAccount; }
    public BigDecimal getAmount() { return amount; }
    public Currency getCurrency() { return currency; }
    public String getDescription() { return description; }
    public TransferStatus getStatus() { return status; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestHash() { return requestHash; }
    public String getRiskReason() { return riskReason; }
    public UUID getReviewedBy() { return reviewedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCompletedAt() { return completedAt; }
    public Instant getReviewedAt() { return reviewedAt; }
}
