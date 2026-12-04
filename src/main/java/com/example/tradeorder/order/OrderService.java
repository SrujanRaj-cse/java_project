package com.example.tradeorder.order;

import com.example.tradeorder.common.ResourceNotFoundException;
import com.example.tradeorder.matching.MatchingEngine;
import com.example.tradeorder.stock.Stock;
import com.example.tradeorder.stock.StockRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;

import java.util.concurrent.locks.Lock;

/** Acquires the stock lock outside the transaction and retains it through post-commit recovery. */
@Service
public class OrderService {
    private static final int MAX_ATTEMPTS = 3;
    private final OrderRepository orderRepository;
    private final StockRepository stockRepository;
    private final MatchingEngine matchingEngine;
    private final OrderTransactionService transactions;

    public OrderService(OrderRepository orderRepository, StockRepository stockRepository,
                        MatchingEngine matchingEngine, OrderTransactionService transactions) {
        this.orderRepository = orderRepository;
        this.stockRepository = stockRepository;
        this.matchingEngine = matchingEngine;
        this.transactions = transactions;
    }

    public OrderPlacement placeOrder(long accountId, String key, PlaceOrderRequest request) {
        if (key == null || key.isBlank() || key.length() > 128) return transactions.placeOrder(accountId, key, request);
        if (orderRepository.findByAccountIdAndIdempotencyKey(accountId, key).isPresent()) {
            return transactions.placeOrder(accountId, key, request);
        }
        Stock stock = stockRepository.findBySymbol(request.symbol())
                .orElseThrow(() -> new ResourceNotFoundException("Stock " + request.symbol() + " was not found"));
        return withStockLock(stock.getId(), () -> transactions.placeOrder(accountId, key, request));
    }

    public Page<Order> listForAccount(long accountId, OrderStatus status, int page) {
        return transactions.listForAccount(accountId, status, page);
    }

    public Order get(long id) { return transactions.get(id); }

    public Order cancelOrder(long id) {
        Order order = orderRepository.findDetailedById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order " + id + " was not found"));
        return withStockLock(order.getStock().getId(), () -> transactions.cancelOrder(id));
    }

    private <T> T withStockLock(long stockId, java.util.function.Supplier<T> command) {
        Lock lock = matchingEngine.lockForStock(stockId);
        lock.lock();
        try {
            for (int attempt = 1; ; attempt++) {
                try {
                    // The transactional proxy returns only after afterCommit and afterCompletion callbacks finish.
                    return command.get();
                } catch (OptimisticLockingFailureException conflict) {
                    if (attempt >= MAX_ATTEMPTS) throw conflict;
                    pauseBeforeRetry(attempt);
                }
            }
        } finally {
            lock.unlock();
        }
    }

    private void pauseBeforeRetry(int failedAttempt) {
        try {
            Thread.sleep(10L * failedAttempt);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ObjectOptimisticLockingFailureException(Order.class, "retry interrupted");
        }
    }
}
