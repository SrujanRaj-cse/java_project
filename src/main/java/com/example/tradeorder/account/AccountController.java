package com.example.tradeorder.account;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController @RequestMapping("/api/v1")
public class AccountController {
    private final AccountService service; public AccountController(AccountService service) { this.service=service; }
    @PostMapping("/users/{userId}/accounts") @ResponseStatus(HttpStatus.CREATED) public AccountResponse create(@PathVariable long userId, @Valid @RequestBody CreateAccountRequest request) { return AccountMapper.toResponse(service.create(userId, request)); }
    @GetMapping("/users/{userId}/accounts") public List<AccountResponse> list(@PathVariable long userId) { return service.listForUser(userId).stream().map(AccountMapper::toResponse).toList(); }
    @GetMapping("/accounts/{id}") public AccountResponse get(@PathVariable long id) { return AccountMapper.toResponse(service.get(id)); }
    @PostMapping("/accounts/{id}/deposits") public AccountResponse deposit(@PathVariable long id, @Valid @RequestBody DepositRequest request) { return AccountMapper.toResponse(service.deposit(id, request.amount())); }
}
