package kz.portfolio.payflow.ledger;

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
import kz.portfolio.payflow.transfer.Transfer;

@Entity
@Table(name = "ledger_entries")
public class LedgerEntry {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transfer_id")
    private Transfer transfer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private LedgerDirection direction;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "balance_after", nullable = false, precision = 19, scale = 2)
    private BigDecimal balanceAfter;

    @Column(nullable = false, length = 120)
    private String description;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LedgerEntry() {
    }

    private LedgerEntry(
            Transfer transfer,
            Account account,
            LedgerDirection direction,
            BigDecimal amount,
            String description) {
        this.transfer = transfer;
        this.account = account;
        this.direction = direction;
        this.amount = amount;
        this.balanceAfter = account.getBalance();
        this.description = description;
    }

    public static LedgerEntry forTransfer(
            Transfer transfer, Account account, LedgerDirection direction, BigDecimal amount) {
        return new LedgerEntry(transfer, account, direction, amount, "TRANSFER");
    }

    public static LedgerEntry sandboxTopUp(Account account, BigDecimal amount) {
        return new LedgerEntry(null, account, LedgerDirection.CREDIT, amount, "SANDBOX_TOP_UP");
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
