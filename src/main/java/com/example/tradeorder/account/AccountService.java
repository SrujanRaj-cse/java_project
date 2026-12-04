package com.example.tradeorder.account;

import com.example.tradeorder.common.ResourceNotFoundException;
import com.example.tradeorder.audit.AuditService;
import com.example.tradeorder.user.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class AccountService {
    private final AccountRepository repository; private final UserService userService; private final AuditService auditService;
    public AccountService(AccountRepository repository, UserService userService, AuditService auditService) { this.repository = repository; this.userService = userService; this.auditService = auditService; }
    @Transactional public Account create(long userId, CreateAccountRequest request) { Account account = repository.save(AccountMapper.toEntity(userService.get(userId), request.currency())); auditService.record("ACCOUNT", account.getId(), "CREATED", null, "{\"currency\":\"" + account.getCurrency() + "\",\"balance\":\"0.0000\"}"); return account; }
    public List<Account> listForUser(long userId) { userService.get(userId); return repository.findByUserId(userId); }
    public Account get(long id) { return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Account " + id + " was not found")); }
    @Transactional public Account deposit(long id, BigDecimal amount) { Account account = get(id); BigDecimal before = account.getCashBalance(); account.deposit(amount); auditService.record("ACCOUNT", account.getId(), "DEPOSITED", "{\"balance\":\"" + before.toPlainString() + "\"}", "{\"balance\":\"" + account.getCashBalance().toPlainString() + "\",\"amount\":\"" + amount.toPlainString() + "\"}"); return account; }
}
