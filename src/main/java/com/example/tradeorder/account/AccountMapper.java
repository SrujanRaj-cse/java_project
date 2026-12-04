package com.example.tradeorder.account;

import com.example.tradeorder.user.User;

import java.math.BigDecimal;
import java.time.Instant;

public final class AccountMapper {
    private AccountMapper() {}

    public static Account toEntity(User user, String currency) {
        return new Account(user, BigDecimal.ZERO.setScale(4), BigDecimal.ZERO.setScale(4), currency, Instant.now());
    }

    public static AccountResponse toResponse(Account account) {
        return new AccountResponse(account.getId(), account.getUser().getId(), account.getCashBalance(),
                account.getReservedCash(), account.getCashBalance().subtract(account.getReservedCash()),
                account.getCurrency(), account.getCreatedAt());
    }
}
