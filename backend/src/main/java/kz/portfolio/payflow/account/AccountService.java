package kz.portfolio.payflow.account;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.util.List;
import java.util.UUID;
import kz.portfolio.payflow.audit.AuditService;
import kz.portfolio.payflow.common.BadRequestException;
import kz.portfolio.payflow.common.ForbiddenException;
import kz.portfolio.payflow.common.NotFoundException;
import kz.portfolio.payflow.ledger.LedgerEntry;
import kz.portfolio.payflow.ledger.LedgerEntryRepository;
import kz.portfolio.payflow.user.AppUser;
import kz.portfolio.payflow.user.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final LedgerEntryRepository ledgerRepository;
    private final AuditService auditService;
    private final BigDecimal maxTopUp;
    private final SecureRandom random = new SecureRandom();

    public AccountService(
            AccountRepository accountRepository,
            UserRepository userRepository,
            LedgerEntryRepository ledgerRepository,
            AuditService auditService,
            @Value("${payflow.sandbox.max-top-up}") BigDecimal maxTopUp) {
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.ledgerRepository = ledgerRepository;
        this.auditService = auditService;
        this.maxTopUp = maxTopUp;
    }

    @Transactional
    public AccountResponse create(UUID userId, CreateAccountRequest request) {
        AppUser owner = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("USER_NOT_FOUND", "Пользователь не найден"));
        Account saved = accountRepository.save(new Account(owner, nextAccountNumber(), request.currency()));
        auditService.record(userId, "ACCOUNT_CREATED", "ACCOUNT", saved.getId(), request.currency().name());
        return AccountResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> list(UUID userId) {
        return accountRepository.findAllByOwnerIdOrderByCreatedAtDesc(userId).stream()
                .map(AccountResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public AccountResponse get(UUID userId, UUID accountId) {
        return accountRepository.findByIdAndOwnerId(accountId, userId)
                .map(AccountResponse::from)
                .orElseThrow(() -> new NotFoundException("ACCOUNT_NOT_FOUND", "Счёт не найден"));
    }

    @Transactional
    public AccountResponse topUp(UUID userId, UUID accountId, TopUpRequest request) {
        BigDecimal amount = request.amount().setScale(2, RoundingMode.UNNECESSARY);
        if (amount.compareTo(maxTopUp) > 0) {
            throw new BadRequestException("TOP_UP_LIMIT_EXCEEDED", "Превышен лимит тестового пополнения");
        }
        Account account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new NotFoundException("ACCOUNT_NOT_FOUND", "Счёт не найден"));
        if (!account.getOwner().getId().equals(userId)) {
            throw new ForbiddenException("ACCOUNT_ACCESS_DENIED", "Нет доступа к счёту");
        }
        account.credit(amount);
        ledgerRepository.save(LedgerEntry.sandboxTopUp(account, amount));
        auditService.record(userId, "SANDBOX_TOP_UP", "ACCOUNT", accountId, "amount=" + amount);
        return AccountResponse.from(account);
    }

    private String nextAccountNumber() {
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder value = new StringBuilder("PF");
            for (int i = 0; i < 18; i++) {
                value.append(random.nextInt(10));
            }
            String candidate = value.toString();
            if (!accountRepository.existsByAccountNumber(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Не удалось сгенерировать номер счёта");
    }
}
