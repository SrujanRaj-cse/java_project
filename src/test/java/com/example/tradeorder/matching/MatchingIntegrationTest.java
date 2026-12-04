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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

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

    @Test
    void fiftyParallelOrdersPreserveCashShareAndIdempotencyInvariants() throws Exception {
        Stock stock = createStock();
        Account account = createAccount("parallel", new BigDecimal("10.0000"));
        holdingRepository.saveAndFlush(new Holding(account, stock, 10, 0,
                new BigDecimal("5.0000"), Instant.now(), Instant.now()));
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(20);
        try {
            java.util.List<Future<Boolean>> results = new java.util.ArrayList<>();
            for (int i = 0; i < 50; i++) {
                final int index = i;
                results.add(executor.submit(() -> {
                    start.await();
                    Side side = index < 25 ? Side.BUY : Side.SELL;
                    String key = "parallel-" + index + "-" + UUID.randomUUID();
                    try {
                        orderService.placeOrder(account.getId(), key,
                                new PlaceOrderRequest(stock.getSymbol(), side, BigDecimal.ONE, BigDecimal.ONE));
                        return true;
                    } catch (com.example.tradeorder.order.InsufficientFundsException
                             | com.example.tradeorder.order.InsufficientSharesException expected) {
                        return false;
                    }
                }));
            }
            start.countDown();
            long accepted = 0;
            for (Future<Boolean> result : results) if (result.get(30, TimeUnit.SECONDS)) accepted++;
            assertThat(accepted).isEqualTo(20);
        } finally {
            executor.shutdownNow();
        }

        Account after = accountRepository.findById(account.getId()).orElseThrow();
        Holding holdingAfter = holdingRepository.findByAccountIdAndStockId(account.getId(), stock.getId()).orElseThrow();
        java.util.List<Order> accountOrders = orderRepository.findAll().stream()
                .filter(order -> order.getAccount().getId().equals(account.getId())).toList();
        assertThat(after.getCashBalance()).isEqualByComparingTo("10.0000");
        assertThat(after.getReservedCash()).isEqualByComparingTo("10.0000");
        assertThat(after.getAvailableCash()).isNotNegative();
        assertThat(holdingAfter.getQuantity()).isEqualTo(10L);
        assertThat(holdingAfter.getReservedQuantity()).isEqualTo(10L);
        assertThat(holdingAfter.getReservedQuantity()).isLessThanOrEqualTo(holdingAfter.getQuantity());
        assertThat(accountOrders).hasSize(20);
        assertThat(accountOrders.stream().map(Order::getIdempotencyKey).distinct()).hasSize(20);
        assertThat(matchingEngine.depth(stock.getId(), 10).bids()).singleElement()
                .satisfies(level -> assertThat(level.quantity()).isEqualTo(10L));
        assertThat(matchingEngine.depth(stock.getId(), 10).asks()).singleElement()
                .satisfies(level -> assertThat(level.quantity()).isEqualTo(10L));
    }

    private Account createAccount(String label) {
        return createAccount(label, new BigDecimal("1000.0000"));
    }

    private Account createAccount(String label, BigDecimal cash) {
        String email = label + "-" + UUID.randomUUID() + "@example.com";
        User user = userRepository.saveAndFlush(new User(email, label, Instant.now()));
        return accountRepository.saveAndFlush(new Account(user, cash,
                BigDecimal.ZERO.setScale(4), "USD", Instant.now()));
    }

    private Stock createStock() {
        String symbol = "IT" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        return stockRepository.saveAndFlush(new Stock(symbol, "Integration Test Stock", "TEST",
                new BigDecimal("10.0000"), true));
    }
}
