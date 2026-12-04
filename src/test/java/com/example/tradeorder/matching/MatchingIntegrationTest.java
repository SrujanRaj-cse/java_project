package com.example.tradeorder.matching;

import com.example.tradeorder.account.Account;
import com.example.tradeorder.account.AccountRepository;
import com.example.tradeorder.audit.AuditService;
import com.example.tradeorder.order.Order;
import com.example.tradeorder.order.OrderRepository;
import com.example.tradeorder.order.OrderStatus;
import com.example.tradeorder.order.PlaceOrderRequest;
import com.example.tradeorder.order.Side;
import com.example.tradeorder.order.OrderService;
import com.example.tradeorder.portfolio.Holding;
import com.example.tradeorder.portfolio.HoldingRepository;
import com.example.tradeorder.stock.Stock;
import com.example.tradeorder.stock.StockRepository;
import com.example.tradeorder.user.User;
import com.example.tradeorder.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class MatchingIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("matching_test").withUsername("test_user").withPassword("test_password");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired MatchingEngine matchingEngine;
    @Autowired OrderBookRecovery recovery;
    @Autowired OrderService orderService;
    @Autowired UserRepository userRepository;
    @Autowired AccountRepository accountRepository;
    @Autowired StockRepository stockRepository;
    @Autowired OrderRepository orderRepository;
    @Autowired HoldingRepository holdingRepository;
    @MockBean AuditService auditService;

    @BeforeEach
    void resetAuditFailureHook() {
        org.mockito.Mockito.reset(auditService);
    }

    @Test
    void rebuildsOpenOrdersAfterBookIsLost() {
        Stock stock = createStock();
        Account account = createAccount("recovery");
        orderRepository.saveAndFlush(new Order(account, stock, Side.SELL, new BigDecimal("12.0000"),
                4, 1, OrderStatus.PARTIALLY_FILLED, "recover-" + UUID.randomUUID(), Instant.now(), Instant.now()));

        matchingEngine.clearStock(stock.getId());
        recovery.rebuildStock(stock.getId());

        assertThat(matchingEngine.depth(stock.getId(), 10).asks())
                .singleElement().satisfies(level -> {
                    assertThat(level.price()).isEqualByComparingTo("12.0000");
                    assertThat(level.quantity()).isEqualTo(3);
                });
    }

    @Test
    void transactionRollbackLeavesCommittedBookAndRowsConsistent() {
        Stock stock = createStock();
        Account seller = createAccount("seller");
        Account buyer = createAccount("buyer");
        String suffix = UUID.randomUUID().toString();
        Order restingSell = orderRepository.saveAndFlush(new Order(seller, stock, Side.SELL,
                new BigDecimal("10.0000"), 2, 0, OrderStatus.NEW, "sell-" + suffix, Instant.now(), Instant.now()));
        matchingEngine.clearStock(stock.getId());
        recovery.rebuildStock(stock.getId());
        var before = matchingEngine.depth(stock.getId(), 10);
        doThrow(new IllegalStateException("forced post-settlement failure"))
                .when(auditService).record(anyString(), any(), eq("PLACED"), any(), any());

        assertThrows(IllegalStateException.class, () -> orderService.placeOrder(buyer.getId(), "buy-" + suffix,
                new PlaceOrderRequest(stock.getSymbol(), Side.BUY, new BigDecimal("10.0000"), new BigDecimal("2"))));

        assertThat(orderRepository.findByAccountIdAndIdempotencyKey(buyer.getId(), "buy-" + suffix)).isEmpty();
        assertThat(orderRepository.findById(restingSell.getId()).orElseThrow().getStatus()).isEqualTo(OrderStatus.NEW);
        assertThat(matchingEngine.depth(stock.getId(), 10)).isEqualTo(before);
        assertThat(accountRepository.findById(buyer.getId()).orElseThrow().getReservedCash()).isEqualByComparingTo("0.0000");
    }

    @Test
    void settlementRollbackLeavesCashAndHoldingsUnchanged() {
        Stock stock = createStock();
        Account seller = createAccount("settlement-seller");
        Account buyer = createAccount("settlement-buyer");
        Holding sellerHolding = holdingRepository.saveAndFlush(new Holding(seller, stock, 5, 2,
                new BigDecimal("7.0000"), Instant.now(), Instant.now()));
        String suffix = UUID.randomUUID().toString();
        orderRepository.saveAndFlush(new Order(seller, stock, Side.SELL, new BigDecimal("9.0000"),
                2, 0, OrderStatus.NEW, "settle-sell-" + suffix, Instant.now(), Instant.now()));
        matchingEngine.clearStock(stock.getId());
        recovery.rebuildStock(stock.getId());
        AtomicReference<BigDecimal> buyerCashDuringTransaction = new AtomicReference<>();
        AtomicReference<Long> sellerSharesDuringTransaction = new AtomicReference<>();
        doAnswer(invocation -> {
            if ("PLACED".equals(invocation.getArgument(2))) {
                buyerCashDuringTransaction.set(accountRepository.findById(buyer.getId()).orElseThrow().getCashBalance());
                sellerSharesDuringTransaction.set(holdingRepository.findByAccountIdAndStockId(seller.getId(), stock.getId())
                        .orElseThrow().getQuantity());
                throw new IllegalStateException("force rollback after settlement");
            }
            return null;
        }).when(auditService).record(anyString(), any(), anyString(), any(), any());

        assertThrows(IllegalStateException.class, () -> orderService.placeOrder(buyer.getId(), "settle-buy-" + suffix,
                new PlaceOrderRequest(stock.getSymbol(), Side.BUY, new BigDecimal("10.0000"), new BigDecimal("2"))));

        assertThat(buyerCashDuringTransaction.get()).isEqualByComparingTo("982.0000");
        assertThat(sellerSharesDuringTransaction.get()).isEqualTo(3L);
        Account buyerAfterRollback = accountRepository.findById(buyer.getId()).orElseThrow();
        Account sellerAfterRollback = accountRepository.findById(seller.getId()).orElseThrow();
        Holding sellerHoldingAfterRollback = holdingRepository.findById(sellerHolding.getId()).orElseThrow();
        assertThat(buyerAfterRollback.getCashBalance()).isEqualByComparingTo("1000.0000");
        assertThat(buyerAfterRollback.getReservedCash()).isEqualByComparingTo("0.0000");
        assertThat(sellerAfterRollback.getCashBalance()).isEqualByComparingTo("1000.0000");
        assertThat(sellerHoldingAfterRollback.getQuantity()).isEqualTo(5L);
        assertThat(sellerHoldingAfterRollback.getReservedQuantity()).isEqualTo(2L);
    }

    private Account createAccount(String label) {
        String email = label + "-" + UUID.randomUUID() + "@example.com";
        User user = userRepository.saveAndFlush(new User(email, label, Instant.now()));
        return accountRepository.saveAndFlush(new Account(user, new BigDecimal("1000.0000"),
                BigDecimal.ZERO.setScale(4), "USD", Instant.now()));
    }

    private Stock createStock() {
        String symbol = "IT" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        return stockRepository.saveAndFlush(new Stock(symbol, "Integration Test Stock", "TEST",
                new BigDecimal("10.0000"), true));
    }
}
