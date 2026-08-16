package kz.portfolio.payflow.account;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import kz.portfolio.payflow.security.AuthenticatedUser;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping("/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Открыть тестовый счёт")
    AccountResponse create(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody CreateAccountRequest request) {
        return accountService.create(user.id(), request);
    }

    @GetMapping("/accounts")
    @Operation(summary = "Получить свои счета")
    List<AccountResponse> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return accountService.list(user.id());
    }

    @GetMapping("/accounts/{accountId}")
    @Operation(summary = "Получить свой счёт")
    AccountResponse get(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID accountId) {
        return accountService.get(user.id(), accountId);
    }

    @PostMapping("/sandbox/accounts/{accountId}/top-up")
    @Operation(summary = "Пополнить счёт тестовыми деньгами", description = "Только для демонстрационной среды")
    AccountResponse topUp(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID accountId,
            @Valid @RequestBody TopUpRequest request) {
        return accountService.topUp(user.id(), accountId, request);
    }
}
