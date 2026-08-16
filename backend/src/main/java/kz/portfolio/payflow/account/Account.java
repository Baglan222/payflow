package kz.portfolio.payflow.account;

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
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import kz.portfolio.payflow.common.BadRequestException;
import kz.portfolio.payflow.user.AppUser;

@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private AppUser owner;

    @Column(name = "account_number", nullable = false, unique = true, length = 20)
    private String accountNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 3)
    private Currency currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountStatus status;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Account() {
    }

    public Account(AppUser owner, String accountNumber, Currency currency) {
        this.owner = owner;
        this.accountNumber = accountNumber;
        this.currency = currency;
        this.status = AccountStatus.ACTIVE;
        this.balance = new BigDecimal("0.00");
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = createdAt == null ? now : createdAt;
        updatedAt = now;
    }

    public void debit(BigDecimal amount) {
        requireActive();
        requireSufficientFunds(amount);
        balance = balance.subtract(amount);
        updatedAt = Instant.now();
    }

    public void credit(BigDecimal amount) {
        requireActive();
        balance = balance.add(amount);
        updatedAt = Instant.now();
    }

    public void requireActive() {
        if (status != AccountStatus.ACTIVE) {
            throw new BadRequestException("ACCOUNT_NOT_ACTIVE", "Счёт недоступен для операций");
        }
    }

    public void requireSufficientFunds(BigDecimal amount) {
        if (balance.compareTo(amount) < 0) {
            throw new BadRequestException("INSUFFICIENT_FUNDS", "Недостаточно средств на счёте");
        }
    }

    public UUID getId() { return id; }
    public AppUser getOwner() { return owner; }
    public String getAccountNumber() { return accountNumber; }
    public Currency getCurrency() { return currency; }
    public AccountStatus getStatus() { return status; }
    public BigDecimal getBalance() { return balance; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
