package kz.portfolio.payflow.transfer;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import kz.portfolio.payflow.security.AuthenticatedUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/transfers")
@Tag(name = "Admin review")
public class AdminTransferController {

    private final TransferService transferService;

    public AdminTransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    @GetMapping("/pending")
    @Operation(summary = "Получить переводы на ручной проверке")
    List<TransferResponse> pending() {
        return transferService.pendingReview();
    }

    @PostMapping("/{transferId}/approve")
    @Operation(summary = "Одобрить перевод")
    TransferResponse approve(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable UUID transferId) {
        return transferService.approve(admin.id(), transferId);
    }

    @PostMapping("/{transferId}/reject")
    @Operation(summary = "Отклонить перевод")
    TransferResponse reject(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable UUID transferId,
            @Valid @RequestBody RejectTransferRequest request) {
        return transferService.reject(admin.id(), transferId, request);
    }
}
