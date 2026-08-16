package kz.portfolio.payflow.transfer;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import kz.portfolio.payflow.account.Account;
import kz.portfolio.payflow.account.AccountRepository;
import kz.portfolio.payflow.audit.AuditService;
import kz.portfolio.payflow.common.BadRequestException;
import kz.portfolio.payflow.common.ConflictException;
import kz.portfolio.payflow.common.ForbiddenException;
import kz.portfolio.payflow.common.NotFoundException;
import kz.portfolio.payflow.ledger.LedgerDirection;
import kz.portfolio.payflow.ledger.LedgerEntry;
import kz.portfolio.payflow.ledger.LedgerEntryRepository;
import kz.portfolio.payflow.outbox.OutboxService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransferService {

    private final TransferRepository transferRepository;
    private final AccountRepository accountRepository;
    private final LedgerEntryRepository ledgerRepository;
    private final OutboxService outboxService;
    private final AuditService auditService;
    private final TransferMetrics metrics;
    private final BigDecimal reviewThreshold;
    private final int velocityLimit;
    private final Duration velocityWindow;

    public TransferService(
            TransferRepository transferRepository,
            AccountRepository accountRepository,
            LedgerEntryRepository ledgerRepository,
            OutboxService outboxService,
            AuditService auditService,
            TransferMetrics metrics,
            @Value("${payflow.antifraud.review-threshold}") BigDecimal reviewThreshold,
            @Value("${payflow.antifraud.velocity-limit}") int velocityLimit,
            @Value("${payflow.antifraud.velocity-window}") Duration velocityWindow) {
        this.transferRepository = transferRepository;
        this.accountRepository = accountRepository;
        this.ledgerRepository = ledgerRepository;
        this.outboxService = outboxService;
        this.auditService = auditService;
        this.metrics = metrics;
        this.reviewThreshold = reviewThreshold;
        this.velocityLimit = velocityLimit;
        this.velocityWindow = velocityWindow;
    }

    @Transactional
    public TransferResponse create(UUID userId, String idempotencyKey, CreateTransferRequest request) {
        validateIdempotencyKey(idempotencyKey);
        if (request.sourceAccountId().equals(request.destinationAccountId())) {
            throw new BadRequestException("SAME_ACCOUNT", "Счета отправителя и получателя должны отличаться");
        }

        BigDecimal amount = request.amount().setScale(2, RoundingMode.UNNECESSARY);
        String description = normalizeDescription(request.description());
        String requestHash = hash(request, amount, description);

        var existing = transferRepository.findBySourceAccountIdAndSourceAccountOwnerIdAndIdempotencyKey(
                request.sourceAccountId(), userId, idempotencyKey);
        if (existing.isPresent()) {
            if (!existing.get().getRequestHash().equals(requestHash)) {
                throw new ConflictException(
                        "IDEMPOTENCY_KEY_REUSED",
                        "Idempotency-Key уже использован для другого запроса");
            }
            return TransferResponse.from(existing.get());
        }

        LockedAccounts accounts = lockAccounts(request.sourceAccountId(), request.destinationAccountId());
        Account source = accounts.source();
        Account destination = accounts.destination();

        // A concurrent retry may have committed while this request was waiting for the account lock.
        // Rechecking under the lock prevents both requests from reaching the unique constraint together.
        var concurrentExisting = transferRepository.findBySourceAccountIdAndSourceAccountOwnerIdAndIdempotencyKey(
                request.sourceAccountId(), userId, idempotencyKey);
        if (concurrentExisting.isPresent()) {
            if (!concurrentExisting.get().getRequestHash().equals(requestHash)) {
                throw new ConflictException(
                        "IDEMPOTENCY_KEY_REUSED",
                        "Idempotency-Key уже использован для другого запроса");
            }
            return TransferResponse.from(concurrentExisting.get());
        }

        if (!source.getOwner().getId().equals(userId)) {
            throw new ForbiddenException("ACCOUNT_ACCESS_DENIED", "Нет доступа к счёту отправителя");
        }
        validateAccounts(source, destination, request);
        source.requireSufficientFunds(amount);

        String riskReason = riskReason(userId, amount);

        Transfer transfer = transferRepository.save(new Transfer(
                source,
                destination,
                amount,
                request.currency(),
                description,
                idempotencyKey,
                requestHash));

        if (riskReason != null) {
            transfer.flagForReview(riskReason);
            outboxService.enqueueTransfer(transfer.getId(), "TRANSFER_REVIEW_REQUIRED", payload(transfer));
            auditService.record(userId, "TRANSFER_REVIEW_REQUIRED", "TRANSFER", transfer.getId(), riskReason);
            metrics.review();
        } else {
            execute(transfer, source, destination, null);
            auditService.record(userId, "TRANSFER_COMPLETED", "TRANSFER", transfer.getId(), "amount=" + amount);
        }
        return TransferResponse.from(transfer);
    }

    @Transactional(readOnly = true)
    public TransferResponse get(UUID userId, UUID transferId) {
        Transfer transfer = transferRepository.findDetailedById(transferId)
                .orElseThrow(() -> new NotFoundException("TRANSFER_NOT_FOUND", "Перевод не найден"));
        requireParticipant(userId, transfer);
        return TransferResponse.from(transfer);
    }

    @Transactional(readOnly = true)
    public Page<TransferResponse> list(UUID userId, Pageable pageable) {
        return transferRepository
                .findBySourceAccountOwnerIdOrDestinationAccountOwnerId(userId, userId, pageable)
                .map(TransferResponse::from);
    }

    @Transactional(readOnly = true)
    public List<TransferResponse> pendingReview() {
        return transferRepository.findAllByStatusOrderByCreatedAtAsc(TransferStatus.PENDING_REVIEW).stream()
                .map(TransferResponse::from)
                .toList();
    }

    @Transactional
    public TransferResponse approve(UUID adminId, UUID transferId) {
        Transfer transfer = transferRepository.findDetailedForUpdateById(transferId)
                .orElseThrow(() -> new NotFoundException("TRANSFER_NOT_FOUND", "Перевод не найден"));
        if (transfer.getStatus() != TransferStatus.PENDING_REVIEW) {
            throw new ConflictException("TRANSFER_NOT_REVIEWABLE", "Перевод не ожидает проверки");
        }
        LockedAccounts accounts = lockAccounts(
                transfer.getSourceAccount().getId(), transfer.getDestinationAccount().getId());
        validateAccounts(accounts.source(), accounts.destination(), transfer.getCurrency());
        execute(transfer, accounts.source(), accounts.destination(), adminId);
        auditService.record(adminId, "TRANSFER_APPROVED", "TRANSFER", transferId, "manual review");
        return TransferResponse.from(transfer);
    }

    @Transactional
    public TransferResponse reject(UUID adminId, UUID transferId, RejectTransferRequest request) {
        Transfer transfer = transferRepository.findDetailedForUpdateById(transferId)
                .orElseThrow(() -> new NotFoundException("TRANSFER_NOT_FOUND", "Перевод не найден"));
        transfer.reject(adminId, request.reason().trim());
        outboxService.enqueueTransfer(transfer.getId(), "TRANSFER_REJECTED", payload(transfer));
        auditService.record(adminId, "TRANSFER_REJECTED", "TRANSFER", transferId, request.reason().trim());
        metrics.rejected();
        return TransferResponse.from(transfer);
    }

    private void execute(Transfer transfer, Account source, Account destination, UUID reviewerId) {
        source.debit(transfer.getAmount());
        destination.credit(transfer.getAmount());
        transfer.complete(reviewerId);
        ledgerRepository.saveAll(List.of(
                LedgerEntry.forTransfer(transfer, source, LedgerDirection.DEBIT, transfer.getAmount()),
                LedgerEntry.forTransfer(transfer, destination, LedgerDirection.CREDIT, transfer.getAmount())));
        outboxService.enqueueTransfer(transfer.getId(), "TRANSFER_COMPLETED", payload(transfer));
        metrics.completed();
    }

    private LockedAccounts lockAccounts(UUID sourceId, UUID destinationId) {
        UUID firstId = sourceId.toString().compareTo(destinationId.toString()) < 0 ? sourceId : destinationId;
        UUID secondId = firstId.equals(sourceId) ? destinationId : sourceId;
        Account first = accountRepository.findByIdForUpdate(firstId)
                .orElseThrow(() -> new NotFoundException("ACCOUNT_NOT_FOUND", "Счёт не найден"));
        Account second = accountRepository.findByIdForUpdate(secondId)
                .orElseThrow(() -> new NotFoundException("ACCOUNT_NOT_FOUND", "Счёт не найден"));
        return first.getId().equals(sourceId)
                ? new LockedAccounts(first, second)
                : new LockedAccounts(second, first);
    }

    private void validateAccounts(Account source, Account destination, CreateTransferRequest request) {
        validateAccounts(source, destination, request.currency());
    }

    private void validateAccounts(Account source, Account destination, kz.portfolio.payflow.account.Currency currency) {
        source.requireActive();
        destination.requireActive();
        if (source.getCurrency() != currency || destination.getCurrency() != currency) {
            throw new BadRequestException("CURRENCY_MISMATCH", "Валюты счетов и перевода должны совпадать");
        }
    }

    private String riskReason(UUID userId, BigDecimal amount) {
        if (amount.compareTo(reviewThreshold) >= 0) {
            return "AMOUNT_THRESHOLD";
        }
        long recent = transferRepository.countRecentByOwner(userId, Instant.now().minus(velocityWindow));
        return recent >= velocityLimit ? "VELOCITY_LIMIT" : null;
    }

    private void requireParticipant(UUID userId, Transfer transfer) {
        boolean participant = transfer.getSourceAccount().getOwner().getId().equals(userId)
                || transfer.getDestinationAccount().getOwner().getId().equals(userId);
        if (!participant) {
            throw new NotFoundException("TRANSFER_NOT_FOUND", "Перевод не найден");
        }
    }

    private Map<String, Object> payload(Transfer transfer) {
        return Map.of(
                "eventId", UUID.randomUUID().toString(),
                "transferId", transfer.getId().toString(),
                "status", transfer.getStatus().name(),
                "amount", transfer.getAmount(),
                "currency", transfer.getCurrency().name(),
                "occurredAt", Instant.now().toString());
    }

    private String normalizeDescription(String description) {
        return description == null || description.isBlank() ? null : description.trim();
    }

    private String hash(CreateTransferRequest request, BigDecimal amount, String description) {
        String canonical = request.sourceAccountId() + "|"
                + request.destinationAccountId() + "|"
                + amount.toPlainString() + "|"
                + request.currency().name() + "|"
                + (description == null ? "" : description);
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private void validateIdempotencyKey(String key) {
        if (key == null || key.isBlank() || key.length() < 8 || key.length() > 100) {
            throw new BadRequestException(
                    "INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key должен содержать от 8 до 100 символов");
        }
    }

    private record LockedAccounts(Account source, Account destination) {
    }
}
