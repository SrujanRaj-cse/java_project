package com.example.tradeorder.api;

import com.example.tradeorder.account.Account;
import com.example.tradeorder.account.AccountController;
import com.example.tradeorder.account.AccountService;
import com.example.tradeorder.common.CorrelationIdFilter;
import com.example.tradeorder.common.GlobalExceptionHandler;
import com.example.tradeorder.common.ResourceNotFoundException;
import com.example.tradeorder.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import com.example.tradeorder.security.SecurityConfiguration;
import com.example.tradeorder.security.OwnershipGuard;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AccountController.class)
@Import({GlobalExceptionHandler.class, CorrelationIdFilter.class, SecurityConfiguration.class})
@WithMockUser(username="3")
class AccountControllerTest {
    @Autowired MockMvc mvc;
    @MockBean AccountService service;
    @MockBean OwnershipGuard ownershipGuard;

    private Account account() {
        return new Account(new User("owner@example.com", "Owner", Instant.now()),
                new BigDecimal("25.0000"), new BigDecimal("5.0000"), "USD", Instant.now());
    }

    @Test void createsListsReadsAndDepositsAccounts() throws Exception {
        when(service.create(3L, new com.example.tradeorder.account.CreateAccountRequest("USD"))).thenReturn(account());
        mvc.perform(post("/api/v1/users/3/accounts").contentType(MediaType.APPLICATION_JSON).content("{\"currency\":\"USD\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.currency").value("USD"));
        when(service.listForUser(3L)).thenReturn(List.of(account()));
        mvc.perform(get("/api/v1/users/3/accounts")).andExpect(status().isOk()).andExpect(jsonPath("$[0].available").value("20.0000"));
        when(service.get(8L)).thenReturn(account());
        mvc.perform(get("/api/v1/accounts/8")).andExpect(status().isOk()).andExpect(jsonPath("$.reserved").value("5.0000"));
        when(service.deposit(8L, new BigDecimal("10.2500"))).thenReturn(account());
        mvc.perform(post("/api/v1/accounts/8/deposits").contentType(MediaType.APPLICATION_JSON).content("{\"amount\":10.2500}"))
                .andExpect(status().isOk());
    }

    @Test void rejectsInvalidDepositAndReturnsConsistentNotFound() throws Exception {
        mvc.perform(post("/api/v1/accounts/8/deposits").contentType(MediaType.APPLICATION_JSON).content("{\"amount\":0}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.correlationId").exists());
        when(service.get(404L)).thenThrow(new ResourceNotFoundException("Account 404 was not found"));
        mvc.perform(get("/api/v1/accounts/404")).andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404));
    }
}
