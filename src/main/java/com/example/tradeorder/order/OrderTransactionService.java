package com.example.tradeorder.order;

import com.example.tradeorder.account.Account;
import com.example.tradeorder.account.AccountRepository;
import com.example.tradeorder.audit.AuditService;
import com.example.tradeorder.common.ResourceNotFoundException;
import com.example.tradeorder.matching.BookOrder;
import com.example.tradeorder.matching.BookSide;
import com.example.tradeorder.matching.MatchResult;
import com.example.tradeorder.matching.MatchTrade;
import com.example.tradeorder.matching.MatchingEngine;
import com.example.tradeorder.matching.OrderBookRecovery;
import com.example.tradeorder.matching.SettlementService;
import com.example.tradeorder.portfolio.Holding;
import com.example.tradeorder.portfolio.HoldingRepository;
import com.example.tradeorder.stock.Stock;
import com.example.tradeorder.stock.StockRepository;
import com.example.tradeorder.trade.Trade;
import com.example.tradeorder.trade.TradeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class OrderTransactionService {
    @FunctionalInterface interface AuditRecorder { void record(String type, Long id, String action, String beforeState, String afterState); }

    private final OrderRepository orderRepository;
    private final AccountRepository accountRepository;
    private final StockRepository stockRepository;
    private final HoldingRepository holdingRepository;
    private final AuditRecorder auditService;
    private final MatchingEngine matchingEngine;
    private final TradeRepository tradeRepository;
    private final SettlementService settlementService;
    private final OrderBookRecovery recovery;

    @Autowired
    public OrderTransactionService(OrderRepository orderRepository, AccountRepository accountRepository,
                       StockRepository stockRepository, HoldingRepository holdingRepository,
                       AuditService auditService, MatchingEngine matchingEngine,
                       TradeRepository tradeRepository, SettlementService settlementService,
                       OrderBookRecovery recovery) {
        this(orderRepository, accountRepository, stockRepository, holdingRepository, auditService::record,
                matchingEngine, tradeRepository, settlementService, recovery);
    }

    OrderTransactionService(OrderRepository orderRepository, AccountRepository accountRepository,
                 StockRepository stockRepository, HoldingRepository holdingRepository) {
        this(orderRepository, accountRepository, stockRepository, holdingRepository,
                (type, id, action, before, after) -> {}, new MatchingEngine(), null, new SettlementService() {
                    @Override public void lockAccounts(java.util.List<Long> accountIds) { }
                    @Override public void settle(java.util.List<Trade> trades) { }
                }, null);
    }

    private OrderTransactionService(OrderRepository orderRepository, AccountRepository accountRepository,
                         StockRepository stockRepository, HoldingRepository holdingRepository,
                         AuditRecorder auditService, MatchingEngine matchingEngine,
                         TradeRepository tradeRepository, SettlementService settlementService,
                         OrderBookRecovery recovery) {
        this.orderRepository = orderRepository;
        this.accountRepository = accountRepository;
        this.stockRepository = stockRepository;
        this.holdingRepository = holdingRepository;
        this.auditService = auditService;
        this.matchingEngine = matchingEngine;
        this.tradeRepository = tradeRepository;
        this.settlementService = settlementService;
        this.recovery = recovery;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public OrderPlacement placeOrder(long accountId, String key, PlaceOrderRequest request) {
        if (key == null || key.isBlank() || key.length() > 128) {
            throw new IllegalArgumentException("Idempotency-Key must contain 1 to 128 non-blank characters");
        }
        Order replay = orderRepository.findByAccountIdAndIdempotencyKey(accountId, key).orElse(null);
        if (replay != null) {
            if (!sameRequest(replay, request)) throw new IdempotencyConflictException("Idempotency-Key was already used for a different order request");
            auditService.record("ORDER", replay.getId(), "IDEMPOTENT_REPLAY", null, null);
            return new OrderPlacement(replay, true);
        }
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Account " + accountId + " was not found"));
        Stock stock = stockRepository.findBySymbol(request.symbol())
                .orElseThrow(() -> new ResourceNotFoundException("Stock " + request.symbol() + " was not found"));
        if (!stock.isActive()) throw new InactiveStockException("Stock " + stock.getSymbol() + " is inactive");

        registerAfterCommitRebuild(stock.getId());
        ensureBookLoaded(stock.getId());
        long quantity;
        try { quantity = request.quantity().longValueExact(); }
        catch (ArithmeticException ex) { throw new IllegalArgumentException("Quantity must be a whole number"); }
        if (request.price().scale() > 4) throw new IllegalArgumentException("Price must have at most 4 decimal places");

        java.util.List<Long> accountIdsToLock = new java.util.ArrayList<>();
        accountIdsToLock.add(accountId);
        accountIdsToLock.addAll(orderRepository.findOpenByStockId(stock.getId()).stream()
                .map(order -> order.getAccount().getId()).toList());
        settlementService.lockAccounts(accountIdsToLock);
        if (request.side() == Side.BUY) {
            account.reserveCash(request.price().multiply(BigDecimal.valueOf(quantity)));
        } else {
            Holding holding = holdingRepository.findForUpdate(accountId, stock.getId())
                    .orElseThrow(() -> new InsufficientSharesException("No available shares for " + stock.getSymbol()));
            holding.reserveShares(quantity);
        }

        Instant now = Instant.now();
        Order incoming = orderRepository.save(new Order(account, stock, request.side(), request.price(), quantity,
                0, OrderStatus.NEW, key, now, now));
        MatchResult result = matchingEngine.previewMatch(stock.getId(), toBookOrder(incoming, quantity));
        Map<Long, Order> matchedOrders = loadMatchedOrders(incoming, result);

        applyMatches(incoming, stock, result, matchedOrders);
        auditService.record("ORDER", incoming.getId(), "PLACED", null,
                "{\"side\":\"" + incoming.getSide() + "\",\"symbol\":\"" + stock.getSymbol()
                        + "\",\"price\":\"" + incoming.getPrice().toPlainString() + "\",\"quantity\":" + quantity + "}");
        return new OrderPlacement(incoming, false);
    }

    public Page<Order> listForAccount(long accountId, OrderStatus status, int page) {
        if (!accountRepository.existsById(accountId)) throw new ResourceNotFoundException("Account " + accountId + " was not found");
        return orderRepository.findByAccountIdAndOptionalStatus(accountId, status,
                PageRequest.of(page, 20, Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    public Order get(long id) {
        return orderRepository.findDetailedById(id).orElseThrow(() -> new ResourceNotFoundException("Order " + id + " was not found"));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Order cancelOrder(long id) {
        Order order = get(id);
        long stockId = order.getStock().getId();
        registerAfterCommitRebuild(stockId);
        ensureBookLoaded(stockId);
        settlementService.lockAccounts(java.util.List.of(order.getAccount().getId()));
        OrderStatus oldStatus = order.getStatus();
        long remainder = order.cancel();
        if (order.getSide() == Side.BUY) {
            order.getAccount().releaseCash(order.getPrice().multiply(BigDecimal.valueOf(remainder)));
        } else {
            holdingRepository.findForUpdate(order.getAccount().getId(), stockId)
                        .orElseThrow(() -> new ResourceNotFoundException("Holding was not found")).releaseShares(remainder);
            }
            Order saved = orderRepository.save(order);
            auditService.record("ORDER", saved.getId(), "CANCELLED", "{\"status\":\"" + oldStatus + "\"}",
                    "{\"status\":\"CANCELLED\",\"releasedQuantity\":" + remainder + "}");
            return saved;
    }

    private Map<Long, Order> loadMatchedOrders(Order incoming, MatchResult result) {
        Map<Long, Order> loaded = new HashMap<>();
        loaded.put(incoming.getId(), incoming);
        for (MatchTrade match : result.trades()) {
            loaded.computeIfAbsent(match.buyOrderId(), this::loadOrder);
            loaded.computeIfAbsent(match.sellOrderId(), this::loadOrder);
        }
        return loaded;
    }

    private void applyMatches(Order incoming, Stock stock, MatchResult result, Map<Long, Order> loaded) {
        java.util.List<Trade> persistedTrades = new java.util.ArrayList<>();
        for (MatchTrade match : result.trades()) {
            Order buy = loaded.computeIfAbsent(match.buyOrderId(), this::loadOrder);
            Order sell = loaded.computeIfAbsent(match.sellOrderId(), this::loadOrder);
            buy.applyFill(match.quantity());
            sell.applyFill(match.quantity());
            orderRepository.save(buy);
            if (!sell.equals(buy)) orderRepository.save(sell);
            Trade trade = new Trade(stock, buy, sell, match.price(), match.quantity(), Instant.now());
            Trade persisted = tradeRepository.save(trade);
            persistedTrades.add(persisted);
            stock.updateLastTradedPrice(match.price());
            auditService.record("TRADE", persisted.getId(), "EXECUTED", null,
                    "{\"buyOrderId\":" + match.buyOrderId() + ",\"sellOrderId\":" + match.sellOrderId()
                            + ",\"price\":\"" + match.price().toPlainString() + "\",\"quantity\":" + match.quantity() + "}");
        }
        settlementService.settle(persistedTrades);
    }

    private Order loadOrder(Long id) {
        return orderRepository.findDetailedById(id).orElseThrow(() -> new ResourceNotFoundException("Matched order " + id + " was not found"));
    }

    private BookOrder toBookOrder(Order order, long remaining) {
        return new BookOrder(order.getId(), order.getAccount().getId(), order.getPrice(), remaining,
                order.getCreatedAt(), order.getSide() == Side.BUY ? BookSide.BUY : BookSide.SELL);
    }

    private void ensureBookLoaded(long stockId) {
        if (matchingEngine.hasStockBook(stockId)) return;
        if (recovery != null) recovery.rebuildStock(stockId);
        else {
            matchingEngine.replaceStockOrders(stockId, orderRepository.findOpenByStockId(stockId).stream()
                    .map(order -> toBookOrder(order, order.getQuantity() - order.getFilledQuantity())).toList());
        }
    }

    private void registerAfterCommitRebuild(long stockId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                try {
                    if (recovery != null) recovery.rebuildStock(stockId);
                    else matchingEngine.clearStock(stockId);
                } catch (RuntimeException ex) {
                    matchingEngine.clearStock(stockId);
                }
            }
        });
    }

    private boolean sameRequest(Order order, PlaceOrderRequest request) {
        return order.getStock().getSymbol().equals(request.symbol()) && order.getSide() == request.side()
                && order.getPrice().compareTo(request.price()) == 0
                && order.getQuantity() == request.quantity().longValueExact();
    }
}
