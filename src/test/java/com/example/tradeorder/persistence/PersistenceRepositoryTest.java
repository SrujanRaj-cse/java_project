package com.example.tradeorder.persistence;

import com.example.tradeorder.account.Account;
import com.example.tradeorder.account.AccountRepository;
import com.example.tradeorder.order.Order;
import com.example.tradeorder.order.OrderRepository;
import com.example.tradeorder.order.OrderStatus;
import com.example.tradeorder.order.Side;
import com.example.tradeorder.portfolio.Holding;
import com.example.tradeorder.portfolio.HoldingRepository;
import com.example.tradeorder.stock.Stock;
import com.example.tradeorder.stock.StockRepository;
import com.example.tradeorder.user.User;
import com.example.tradeorder.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.hibernate.Hibernate;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class PersistenceRepositoryTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("trade_order_test")
            .withUsername("test_user")
            .withPassword("test_password");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired UserRepository userRepository;
    @Autowired AccountRepository accountRepository;
    @Autowired StockRepository stockRepository;
    @Autowired OrderRepository orderRepository;
    @Autowired HoldingRepository holdingRepository;
    @Autowired jakarta.persistence.EntityManager entityManager;

    private User user;
    private Account account;
    private Stock stock;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        user = userRepository.saveAndFlush(new User("owner-" + suffix + "@example.com", "Account Owner", Instant.parse("2026-01-01T00:00:00Z")));
        account = accountRepository.saveAndFlush(new Account(user, new BigDecimal("1000.0000"), BigDecimal.ZERO, "USD", Instant.parse("2026-01-01T00:00:00Z")));
        stock = stockRepository.saveAndFlush(new Stock("T" + suffix, "Test Stock", "TEST", new BigDecimal("10.0000"), true));
    }

    @Test
    void rejectsDuplicateUserEmail() {
        assertThrows(DataIntegrityViolationException.class, () ->
                userRepository.saveAndFlush(new User(user.getEmail(), "Duplicate", Instant.now())));
    }

    @Test
    void rejectsNegativeAccountCash() {
        assertThrows(DataIntegrityViolationException.class, () ->
                accountRepository.saveAndFlush(new Account(user, new BigDecimal("-1.0000"), BigDecimal.ZERO, "USD", Instant.now())));
    }

    @Test
    void rejectsReservedCashGreaterThanBalance() {
        assertThrows(DataIntegrityViolationException.class, () ->
                accountRepository.saveAndFlush(new Account(user, new BigDecimal("5.0000"), new BigDecimal("6.0000"), "USD", Instant.now())));
    }

    @Test
    void rejectsNegativeHoldingQuantity() {
        assertThrows(DataIntegrityViolationException.class, () ->
                holdingRepository.saveAndFlush(new Holding(account, stock, -1, 0, BigDecimal.ZERO, Instant.now(), Instant.now())));
    }

    @Test
    void rejectsReservedQuantityGreaterThanHolding() {
        assertThrows(DataIntegrityViolationException.class, () ->
                holdingRepository.saveAndFlush(new Holding(account, stock, 3, 4, BigDecimal.ZERO, Instant.now(), Instant.now())));
    }

    @Test
    void rejectsNonPositiveOrderPrice() {
        assertThrows(DataIntegrityViolationException.class, () ->
                orderRepository.saveAndFlush(new Order(account, stock, Side.BUY, BigDecimal.ZERO, 1, 0,
                        OrderStatus.NEW, "invalid-price", Instant.now(), Instant.now())));
    }

    @Test
    void rejectsNonPositiveOrderQuantity() {
        assertThrows(DataIntegrityViolationException.class, () ->
                orderRepository.saveAndFlush(new Order(account, stock, Side.BUY, new BigDecimal("1.0000"), 0, 0,
                        OrderStatus.NEW, "invalid-quantity", Instant.now(), Instant.now())));
    }

    @Test
    void rejectsOrderFilledBeyondItsQuantity() {
        assertThrows(DataIntegrityViolationException.class, () ->
                orderRepository.saveAndFlush(new Order(account, stock, Side.BUY, new BigDecimal("1.0000"), 1, 2,
                        OrderStatus.PARTIALLY_FILLED, "overfilled", Instant.now(), Instant.now())));
    }

    @Test
    void rejectsNullIdempotencyKey() {
        assertThrows(DataIntegrityViolationException.class, () ->
                orderRepository.saveAndFlush(new Order(account, stock, Side.BUY, new BigDecimal("1.0000"), 1, 0,
                        OrderStatus.NEW, null, Instant.now(), Instant.now())));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rejectsAStaleAccountUpdate() {
        Account firstRead = accountRepository.findById(account.getId()).orElseThrow();
        Account staleRead = accountRepository.findById(account.getId()).orElseThrow();

        firstRead.setCashBalance(new BigDecimal("900.0000"));
        accountRepository.saveAndFlush(firstRead);
        staleRead.setCashBalance(new BigDecimal("800.0000"));

        assertThrows(ObjectOptimisticLockingFailureException.class, () -> accountRepository.saveAndFlush(staleRead));
    }

    @Test
    void findsOnlyOpenOrdersForStockInCreationTimeOrder() {
        Instant early = Instant.parse("2026-02-01T10:00:00Z");
        Instant late = Instant.parse("2026-02-01T10:01:00Z");
        orderRepository.saveAndFlush(order("open-late", OrderStatus.NEW, late));
        orderRepository.saveAndFlush(order("filled", OrderStatus.FILLED, early));
        orderRepository.saveAndFlush(order("partial", OrderStatus.PARTIALLY_FILLED, early));
        orderRepository.saveAndFlush(order("cancelled", OrderStatus.CANCELLED, early));
        entityManager.clear();

        List<Order> openOrders = orderRepository.findOpenByStockId(stock.getId());

        assertThat(openOrders).extracting(Order::getId)
                .containsExactly(
                        orderRepository.findByAccountIdAndIdempotencyKey(account.getId(), "partial").orElseThrow().getId(),
                        orderRepository.findByAccountIdAndIdempotencyKey(account.getId(), "open-late").orElseThrow().getId());
    }

    @Test
    void loadsOrderAccountAndStockWithThePagedHistoryQuery() {
        orderRepository.saveAndFlush(order("history", OrderStatus.NEW, Instant.parse("2026-02-01T10:00:00Z")));
        entityManager.clear();

        Order loaded = orderRepository.findByAccountIdAndOptionalStatus(account.getId(), null, PageRequest.of(0, 10))
                .getContent().get(0);

        assertThat(Hibernate.isInitialized(loaded.getAccount())).isTrue();
        assertThat(Hibernate.isInitialized(loaded.getStock())).isTrue();
    }

    private Order order(String key, OrderStatus status, Instant createdAt) {
        return new Order(account, stock, Side.BUY, new BigDecimal("10.0000"), 10, 0, status, key, createdAt, createdAt);
    }
}
