package com.example.tradeorder.portfolio;

import com.example.tradeorder.security.OwnershipGuard;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("dev")
@RequestMapping("/api/v1/accounts/{accountId}/holdings/seed")
public class DevHoldingSeedController {
    private final DevHoldingSeedService service;
    private final OwnershipGuard access;

    public DevHoldingSeedController(DevHoldingSeedService service, OwnershipGuard access) {
        this.service = service;
        this.access = access;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public HoldingResponse seed(@PathVariable long accountId, @Valid @RequestBody SeedHoldingRequest request) {
        access.requireAccount(accountId);
        return HoldingMapper.toResponse(service.seed(accountId, request));
    }
}
