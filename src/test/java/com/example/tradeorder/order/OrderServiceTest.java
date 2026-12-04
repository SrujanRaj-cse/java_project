package com.example.tradeorder.order;

import com.example.tradeorder.account.Account;
import com.example.tradeorder.account.AccountRepository;
import com.example.tradeorder.portfolio.Holding;
import com.example.tradeorder.portfolio.HoldingRepository;
import com.example.tradeorder.stock.Stock;
import com.example.tradeorder.stock.StockRepository;
import com.example.tradeorder.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock OrderRepository orderRepository;
    @Mock AccountRepository accountRepository;
    @Mock StockRepository stockRepository;
    @Mock HoldingRepository holdingRepository;

    private OrderTransactionService orderService;
    private Account account;
    private Stock stock;

    @BeforeEach
    void setUp() {
        orderService = new OrderTransactionService(orderRepository, accountRepository, stockRepository, holdingRepository);
        User owner = new User("owner@example.com", "Owner", Instant.now());
        account = new Account(owner, new BigDecimal("100.0000"), new BigDecimal("5.0000"), "USD", Instant.now());
        ReflectionTestUtils.setField(account, "id", 42L);
        stock = Mockito.mock(Stock.class);
        lenient().when(stock.getId()).thenReturn(7L);
        lenient().when(stock.getSymbol()).thenReturn("AAPL");
        lenient().when(stock.isActive()).thenReturn(true);
        lenient().when(orderRepository.findByAccountIdAndIdempotencyKey(42L, "key-1")).thenReturn(Optional.empty());
        lenient().when(accountRepository.findById(42L)).thenReturn(Optional.of(account));
        lenient().when(stockRepository.findBySymbol("AAPL")).thenReturn(Optional.of(stock));
        lenient().when(orderRepository.findOpenByStockId(7L)).thenReturn(java.util.List.of());
        lenient().when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order saved = invocation.getArgument(0);
            if (saved.getId() == null) ReflectionTestUtils.setField(saved, "id", 100L);
            return saved;
        });
    }

    @Test
    void reservesExactLimitNotionalForBuyOrder() {
        OrderPlacement placement = orderService.placeOrder(42L, "key-1",
                new PlaceOrderRequest("AAPL", Side.BUY, new BigDecimal("10.0000"), new BigDecimal("3")));

        assertThat(account.getReservedCash()).isEqualByComparingTo("35.0000");
        assertThat(placement.order().getStatus()).isEqualTo(OrderStatus.NEW);
        assertThat(placement.order().getFilledQuantity()).isZero();
    }

    @Test
    void rejectsBuyWhenAvailableCashIsInsufficient() {
        account = new Account(new User("owner@example.com", "Owner", Instant.now()),
                new BigDecimal("20.0000"), new BigDecimal("5.0000"), "USD", Instant.now());
        ReflectionTestUtils.setField(account, "id", 42L);
        when(accountRepository.findById(42L)).thenReturn(Optional.of(account));

        assertThrows(InsufficientFundsException.class, () -> orderService.placeOrder(42L, "key-1",
                new PlaceOrderRequest("AAPL", Side.BUY, new BigDecimal("10.0000"), new BigDecimal("2"))));
        verify(orderRepository, never()).save(any());
    }

    @Test
    void reservesSharesForSellOrder() {
        when(orderRepository.findByAccountIdAndIdempotencyKey(42L, "sell-key")).thenReturn(Optional.empty());
        Holding holding = new Holding(account, stock, 10, 2, new BigDecimal("8.0000"), Instant.now(), Instant.now());
        when(holdingRepository.findForUpdate(anyLong(), org.mockito.ArgumentMatchers.eq(7L))).thenReturn(Optional.of(holding));

        orderService.placeOrder(42L, "sell-key",
                new PlaceOrderRequest("AAPL", Side.SELL, new BigDecimal("11.0000"), new BigDecimal("3")));

        assertThat(holding.getReservedQuantity()).isEqualTo(5);
    }

    @Test
    void returnsOriginalOrderForAccountScopedIdempotentReplay() {
        Order original = new Order(account, stock, Side.BUY, new BigDecimal("10.0000"), 2, 0,
                OrderStatus.NEW, "key-1", Instant.now(), Instant.now());
        when(orderRepository.findByAccountIdAndIdempotencyKey(42L, "key-1")).thenReturn(Optional.of(original));

        OrderPlacement replay = orderService.placeOrder(42L, "key-1",
                new PlaceOrderRequest("AAPL", Side.BUY, new BigDecimal("10.0000"), new BigDecimal("2")));

        assertThat(replay.order()).isSameAs(original);
        assertThat(replay.replayed()).isTrue();
        verify(accountRepository, never()).findById(any());
    }

    @Test
    void cancellationReleasesOnlyUnfilledBuyReservation() {
        account = new Account(new User("owner@example.com", "Owner", Instant.now()),
                new BigDecimal("100.0000"), new BigDecimal("40.0000"), "USD", Instant.now());
        ReflectionTestUtils.setField(account, "id", 42L);
        Order partial = new Order(account, stock, Side.BUY, new BigDecimal("10.0000"), 5, 1,
                OrderStatus.PARTIALLY_FILLED, "partial-key", Instant.now(), Instant.now());
        when(orderRepository.findDetailedById(8L)).thenReturn(Optional.of(partial));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Order cancelled = orderService.cancelOrder(8L);

        assertThat(account.getReservedCash()).isEqualByComparingTo("0.0000");
        assertThat(cancelled.getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void rejectsInactiveOrMissingStockBeforeCreatingOrder() {
        Stock inactive = new Stock("AAPL", "Apple", "NASDAQ", new BigDecimal("10.0000"), false);
        when(stockRepository.findBySymbol("AAPL")).thenReturn(Optional.of(inactive));
        assertThrows(InactiveStockException.class, () -> orderService.placeOrder(42L, "key-1",
                new PlaceOrderRequest("AAPL", Side.BUY, new BigDecimal("10.0000"), new BigDecimal("1"))));
        verify(orderRepository, never()).save(any());
    }

    @Test
    void rejectsSellWhenNoHoldingExists() {
        when(orderRepository.findByAccountIdAndIdempotencyKey(42L, "sell-key")).thenReturn(Optional.empty());
        assertThrows(InsufficientSharesException.class, () -> orderService.placeOrder(42L, "sell-key",
                new PlaceOrderRequest("AAPL", Side.SELL, new BigDecimal("10.0000"), new BigDecimal("1"))));
        verify(orderRepository, never()).save(any());
    }

    @Test
    void rejectsCancellingFilledOrAlreadyCancelledOrders() {
        Order filled = new Order(account, stock, Side.BUY, new BigDecimal("10.0000"), 2, 2,
                OrderStatus.FILLED, "filled-key", Instant.now(), Instant.now());
        when(orderRepository.findDetailedById(90L)).thenReturn(Optional.of(filled));
        assertThrows(OrderNotCancellableException.class, () -> orderService.cancelOrder(90L));
        Order cancelled = new Order(account, stock, Side.BUY, new BigDecimal("10.0000"), 2, 0,
                OrderStatus.CANCELLED, "cancelled-key", Instant.now(), Instant.now());
        when(orderRepository.findDetailedById(91L)).thenReturn(Optional.of(cancelled));
        assertThrows(OrderNotCancellableException.class, () -> orderService.cancelOrder(91L));
    }


    @Test
    void rejectsSameIdempotencyKeyWithDifferentOrderBody() {
        Order original = new Order(account, stock, Side.BUY, new BigDecimal("10.0000"), 2, 0,
                OrderStatus.NEW, "key-1", Instant.now(), Instant.now());
        when(orderRepository.findByAccountIdAndIdempotencyKey(42L, "key-1")).thenReturn(Optional.of(original));

        assertThrows(IdempotencyConflictException.class, () -> orderService.placeOrder(42L, "key-1",
                new PlaceOrderRequest("AAPL", Side.BUY, new BigDecimal("10.0000"), new BigDecimal("3"))));
        verify(accountRepository, never()).findById(any());
    }

}
