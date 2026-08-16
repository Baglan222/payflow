package kz.portfolio.payflow.account;

import jakarta.validation.constraints.NotNull;

public record CreateAccountRequest(@NotNull Currency currency) {
}
