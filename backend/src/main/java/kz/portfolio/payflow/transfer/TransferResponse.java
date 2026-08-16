package kz.portfolio.payflow.transfer;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import kz.portfolio.payflow.account.Currency;

public record TransferResponse(
        UUID id,
        UUID sourceAccountId,
        String sourceAccountNumber,
        UUID destinationAccountId,
        String destinationAccountNumber,
        BigDecimal amount,
        Currency currency,
        String description,
        TransferStatus status,
        String riskReason,
        Instant createdAt,
        Instant completedAt) {

    public static TransferResponse from(Transfer transfer) {
        return new TransferResponse(
                transfer.getId(),
                transfer.getSourceAccount().getId(),
                transfer.getSourceAccount().getAccountNumber(),
                transfer.getDestinationAccount().getId(),
                transfer.getDestinationAccount().getAccountNumber(),
                transfer.getAmount(),
                transfer.getCurrency(),
                transfer.getDescription(),
                transfer.getStatus(),
                transfer.getRiskReason(),
                transfer.getCreatedAt(),
                transfer.getCompletedAt());
    }
}
