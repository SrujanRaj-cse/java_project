package com.example.tradeorder.api;

import com.example.tradeorder.account.Account;
import com.example.tradeorder.common.CorrelationIdFilter;
import com.example.tradeorder.common.GlobalExceptionHandler;
import com.example.tradeorder.portfolio.DevHoldingSeedController;
import com.example.tradeorder.portfolio.DevHoldingSeedService;
import com.example.tradeorder.portfolio.Holding;
import com.example.tradeorder.portfolio.HoldingSeedConflictException;
import com.example.tradeorder.security.OwnershipGuard;
import com.example.tradeorder.security.SecurityConfiguration;
import com.example.tradeorder.stock.Stock;
import com.example.tradeorder.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.test.context.support.WithMockUser;

import java.math.BigDecimal;
import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DevHoldingSeedController.class)
@Import({GlobalExceptionHandler.class, CorrelationIdFilter.class, SecurityConfiguration.class})
@ActiveProfiles("dev")
@WithMockUser(username = "9")
class DevHoldingSeedControllerTest {
    @Autowired MockMvc mvc;
    @MockBean DevHoldingSeedService service;
    @MockBean OwnershipGuard ownershipGuard;

    @Test
    void acceptsStringAverageCostAndReturnsCreatedHolding() throws Exception {
        Account account = new Account(new User("owner@example.com", "Owner", Instant.now()),
                BigDecimal.ZERO.setScale(4), BigDecimal.ZERO.setScale(4), "USD", Instant.now());
        Stock stock = new Stock("AAPL", "Apple", "NASDAQ", new BigDecimal("100.0000"), true);
        Holding holding = new Holding(account, stock, 25, 0, new BigDecimal("96.2500"), Instant.now(), Instant.now());
        ReflectionTestUtils.setField(stock, "id", 3L);
        when(service.seed(eq(9L), any())).thenReturn(holding);

        mvc.perform(post("/api/v1/accounts/9/holdings/seed").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"symbol\":\"AAPL\",\"quantity\":\"25\",\"averageCost\":\"96.2500\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.symbol").value("AAPL"))
                .andExpect(jsonPath("$.quantity").value("25"))
                .andExpect(jsonPath("$.averageCost").value("96.2500"));
    }

    @Test
    void rejectsTooPreciseCostAndDuplicateSeed() throws Exception {
        mvc.perform(post("/api/v1/accounts/9/holdings/seed").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"symbol\":\"AAPL\",\"quantity\":\"25\",\"averageCost\":\"96.25001\"}"))
                .andExpect(status().isBadRequest());
        when(service.seed(eq(9L), any())).thenThrow(new HoldingSeedConflictException("already exists"));
        mvc.perform(post("/api/v1/accounts/9/holdings/seed").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"symbol\":\"AAPL\",\"quantity\":\"25\",\"averageCost\":\"96.2500\"}"))
                .andExpect(status().isConflict());
    }
}
