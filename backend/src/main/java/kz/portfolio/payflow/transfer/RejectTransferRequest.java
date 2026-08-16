package kz.portfolio.payflow.transfer;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectTransferRequest(@NotBlank @Size(max = 250) String reason) {
}
