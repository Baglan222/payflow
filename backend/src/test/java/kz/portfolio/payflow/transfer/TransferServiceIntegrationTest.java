package kz.portfolio.payflow.transfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.UUID;
import kz.portfolio.payflow.account.AccountResponse;
import kz.portfolio.payflow.account.AccountService;
import kz.portfolio.payflow.account.CreateAccountRequest;
import kz.portfolio.payflow.account.Currency;
import kz.portfolio.payflow.account.TopUpRequest;
import kz.portfolio.payflow.auth.AuthResponse;
import kz.portfolio.payflow.auth.AuthService;
import kz.portfolio.payflow.auth.RegisterRequest;
import kz.portfolio.payflow.common.ConflictException;
import kz.portfolio.payflow.ledger.LedgerEntryRepository;
import kz.portfolio.payflow.outbox.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class TransferServiceIntegrationTest {

    @Autowired private AuthService authService;
    @Autowired private AccountService accountService;
    @Autowired private TransferService transferService;
    @Autowired private LedgerEntryRepository ledgerRepository;
    @Autowired private OutboxEventRepository outboxRepository;

    private UUID senderId;
    private UUID receiverId;
    private AccountResponse source;
    private AccountResponse destination;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AuthResponse sender = authService.register(
                new RegisterRequest("sender-" + suffix + "@test.local", "StrongPass1!", "Sender"));
        AuthResponse receiver = authService.register(
                new RegisterRequest("receiver-" + suffix + "@test.local", "StrongPass1!", "Receiver"));
        senderId = sender.userId();
        receiverId = receiver.userId();
        source = accountService.create(senderId, new CreateAccountRequest(Currency.KZT));
        destination = accountService.create(receiverId, new CreateAccountRequest(Currency.KZT));
        accountService.topUp(senderId, source.id(), new TopUpRequest(new BigDecimal("2000000.00")));
    }

    @Test
    void completesTransferAndCreatesBalancedLedgerEntries() {
        CreateTransferRequest request = request("250000.00");

        TransferResponse result = transferService.create(senderId, "transfer-key-0001", request);

        assertThat(result.status()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(accountService.get(senderId, source.id()).balance())
                .isEqualByComparingTo("1750000.00");
        assertThat(accountService.get(receiverId, destination.id()).balance())
                .isEqualByComparingTo("250000.00");
        assertThat(ledgerRepository.count()).isEqualTo(3); // one top-up plus debit and credit
        assertThat(outboxRepository.count()).isEqualTo(1);
    }

    @Test
    void returnsOriginalResultWhenRequestIsRetried() {
        CreateTransferRequest request = request("100000.00");
        TransferResponse first = transferService.create(senderId, "transfer-key-0002", request);

        TransferResponse retried = transferService.create(senderId, "transfer-key-0002", request);

        assertThat(retried.id()).isEqualTo(first.id());
        assertThat(accountService.get(senderId, source.id()).balance())
                .isEqualByComparingTo("1900000.00");
        assertThat(ledgerRepository.count()).isEqualTo(3);
    }

    @Test
    void rejectsSameIdempotencyKeyForDifferentPayload() {
        transferService.create(senderId, "transfer-key-0003", request("100000.00"));

        assertThatThrownBy(() -> transferService.create(
                senderId, "transfer-key-0003", request("100001.00")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("другого запроса");
    }

    @Test
    void holdsLargeTransferForReviewAndMovesMoneyOnlyAfterApproval() {
        TransferResponse pending = transferService.create(
                senderId, "transfer-key-0004", request("1000000.00"));

        assertThat(pending.status()).isEqualTo(TransferStatus.PENDING_REVIEW);
        assertThat(accountService.get(senderId, source.id()).balance())
                .isEqualByComparingTo("2000000.00");

        TransferResponse approved = transferService.approve(senderId, pending.id());

        assertThat(approved.status()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(accountService.get(senderId, source.id()).balance())
                .isEqualByComparingTo("1000000.00");
        assertThat(accountService.get(receiverId, destination.id()).balance())
                .isEqualByComparingTo("1000000.00");
    }

    private CreateTransferRequest request(String amount) {
        return new CreateTransferRequest(
                source.id(), destination.id(), new BigDecimal(amount), Currency.KZT, "Integration test");
    }
}
