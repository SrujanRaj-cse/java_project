package com.example.tradeorder.matching;

import com.example.tradeorder.account.Account;
import com.example.tradeorder.account.AccountRepository;
import com.example.tradeorder.order.Order;
import com.example.tradeorder.order.OrderRepository;
import com.example.tradeorder.order.OrderStatus;
import com.example.tradeorder.order.PlaceOrderRequest;
import com.example.tradeorder.order.Side;
import com.example.tradeorder.order.OrderService;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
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
    @MockBean SettlementService settlementService;

    @BeforeEach
    void allowNoOpSettlement() {
        org.mockito.Mockito.reset(settlementService);
    }

    @Test
    void rebuildsOpenOrdersAfterBookIsLost() {
        Stock stock = stockRepository.findBySymbol("AAPL").orElseThrow();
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
        Stock stock = stockRepository.findBySymbol("AAPL").orElseThrow();
        Account seller = createAccount("seller");
        Account buyer = createAccount("buyer");
        String suffix = UUID.randomUUID().toString();
        Order restingSell = orderRepository.saveAndFlush(new Order(seller, stock, Side.SELL,
                new BigDecimal("10.0000"), 2, 0, OrderStatus.NEW, "sell-" + suffix, Instant.now(), Instant.now()));
        matchingEngine.clearStock(stock.getId());
        recovery.rebuildStock(stock.getId());
        var before = matchingEngine.depth(stock.getId(), 10);
        doThrow(new IllegalStateException("forced settlement failure")).when(settlementService).settle(any());

        assertThrows(IllegalStateException.class, () -> orderService.placeOrder(buyer.getId(), "buy-" + suffix,
                new PlaceOrderRequest("AAPL", Side.BUY, new BigDecimal("10.0000"), new BigDecimal("2"))));

        assertThat(orderRepository.findByAccountIdAndIdempotencyKey(buyer.getId(), "buy-" + suffix)).isEmpty();
        assertThat(orderRepository.findById(restingSell.getId()).orElseThrow().getStatus()).isEqualTo(OrderStatus.NEW);
        assertThat(matchingEngine.depth(stock.getId(), 10)).isEqualTo(before);
        assertThat(accountRepository.findById(buyer.getId()).orElseThrow().getReservedCash()).isEqualByComparingTo("0.0000");
    }

    private Account createAccount(String label) {
        String email = label + "-" + UUID.randomUUID() + "@example.com";
        User user = userRepository.saveAndFlush(new User(email, label, Instant.now()));
        return accountRepository.saveAndFlush(new Account(user, new BigDecimal("1000.0000"),
                BigDecimal.ZERO.setScale(4), "USD", Instant.now()));
    }
}
