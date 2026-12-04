package com.example.tradeorder.portfolio;

import com.example.tradeorder.account.Account;
import com.example.tradeorder.account.AccountService;
import com.example.tradeorder.stock.Stock;
import com.example.tradeorder.stock.StockService;
import com.example.tradeorder.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DevHoldingSeedServiceTest {
    @Mock AccountService accountService;
    @Mock StockService stockService;
    @Mock HoldingRepository holdingRepository;

    private DevHoldingSeedService service;
    private Account account;
    private Stock stock;

    @BeforeEach
    void setUp() {
        service = new DevHoldingSeedService(accountService, stockService, holdingRepository);
        account = new Account(new User("trader@example.com", "Trader", Instant.now()),
                BigDecimal.ZERO.setScale(4), BigDecimal.ZERO.setScale(4), "USD", Instant.now());
        stock = new Stock("AAPL", "Apple", "NASDAQ", new BigDecimal("100.0000"), true);
        ReflectionTestUtils.setField(stock, "id", 3L);
        when(accountService.get(9L)).thenReturn(account);
        when(stockService.getBySymbol("AAPL")).thenReturn(stock);
        when(holdingRepository.findByAccountIdAndStockId(9L, 3L)).thenReturn(Optional.empty());
    }

    @Test
    void createsUnreservedHoldingForDemoSale() {
        when(holdingRepository.save(any(Holding.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Holding created = service.seed(9L, new SeedHoldingRequest("AAPL", 25, new BigDecimal("96.2500")));

        assertThat(created.getStock()).isSameAs(stock);
        assertThat(created.getQuantity()).isEqualTo(25);
        assertThat(created.getReservedQuantity()).isZero();
        assertThat(created.getAverageCost()).isEqualByComparingTo("96.2500");
    }

    @Test
    void rejectsSeedingWhenHoldingAlreadyExists() {
        Holding existing = new Holding(account, stock, 12, 0, new BigDecimal("80.0000"), Instant.now(), Instant.now());
        when(holdingRepository.findByAccountIdAndStockId(9L, 3L)).thenReturn(Optional.of(existing));

        assertThrows(HoldingSeedConflictException.class,
                () -> service.seed(9L, new SeedHoldingRequest("AAPL", 25, new BigDecimal("96.2500"))));
        verify(holdingRepository, never()).save(any());
    }
}
