package com.example.tradeorder.order;

import com.example.tradeorder.account.Account;
import com.example.tradeorder.audit.AuditService;
import com.example.tradeorder.account.AccountRepository;
import com.example.tradeorder.common.ResourceNotFoundException;
import com.example.tradeorder.portfolio.Holding;
import com.example.tradeorder.portfolio.HoldingRepository;
import com.example.tradeorder.stock.Stock;
import com.example.tradeorder.stock.StockRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.Instant;

@Service
@Transactional(readOnly = true)
public class OrderService {
    @FunctionalInterface interface AuditRecorder { void record(String type, Long id, String action, String beforeState, String afterState); }
    private final OrderRepository orderRepository; private final AccountRepository accountRepository;
    private final StockRepository stockRepository; private final HoldingRepository holdingRepository; private final AuditRecorder auditService;
    @org.springframework.beans.factory.annotation.Autowired
    public OrderService(OrderRepository orderRepository, AccountRepository accountRepository, StockRepository stockRepository, HoldingRepository holdingRepository, AuditService auditService) {
        this(orderRepository, accountRepository, stockRepository, holdingRepository, auditService::record);
    }
    OrderService(OrderRepository orderRepository, AccountRepository accountRepository, StockRepository stockRepository, HoldingRepository holdingRepository) { this(orderRepository, accountRepository, stockRepository, holdingRepository, (entityType, entityId, action, beforeState, afterState) -> {}); }
    private OrderService(OrderRepository orderRepository, AccountRepository accountRepository, StockRepository stockRepository, HoldingRepository holdingRepository, AuditRecorder auditService) {
        this.orderRepository = orderRepository; this.accountRepository = accountRepository; this.stockRepository = stockRepository; this.holdingRepository = holdingRepository; this.auditService = auditService;
    }
    @Transactional public OrderPlacement placeOrder(long accountId, String key, PlaceOrderRequest request) {
        if (key == null || key.isBlank() || key.length() > 128) throw new IllegalArgumentException("Idempotency-Key must contain 1 to 128 non-blank characters");
        Order replay = orderRepository.findByAccountIdAndIdempotencyKey(accountId, key).orElse(null);
        if (replay != null) {
            auditService.record("ORDER", replay.getId(), "IDEMPOTENT_REPLAY", null, null);
            return new OrderPlacement(replay, true);
        }
        Account account = accountRepository.findById(accountId).orElseThrow(() -> new ResourceNotFoundException("Account " + accountId + " was not found"));
        Stock stock = stockRepository.findBySymbol(request.symbol()).orElseThrow(() -> new ResourceNotFoundException("Stock " + request.symbol() + " was not found"));
        if (!stock.isActive()) throw new InactiveStockException("Stock " + stock.getSymbol() + " is inactive");
        long quantity;
        try { quantity = request.quantity().longValueExact(); } catch (ArithmeticException ex) { throw new IllegalArgumentException("Quantity must be a whole number"); }
        if (request.price().scale() > 4) throw new IllegalArgumentException("Price must have at most 4 decimal places");
        if (request.side() == Side.BUY) {
            account.reserveCash(request.price().multiply(BigDecimal.valueOf(quantity)));
        } else {
            Holding holding = holdingRepository.findByAccountIdAndStockId(accountId, stock.getId()).orElseThrow(() -> new InsufficientSharesException("No available shares for " + stock.getSymbol()));
            holding.reserveShares(quantity);
        }
        Instant now = Instant.now();
        Order order = new Order(account, stock, request.side(), request.price(), quantity, 0, OrderStatus.NEW, key, now, now);
        Order saved = orderRepository.save(order);
        auditService.record("ORDER", saved.getId(), "PLACED", null,
                "{\"side\":\"" + saved.getSide() + "\",\"symbol\":\"" + stock.getSymbol()
                        + "\",\"price\":\"" + saved.getPrice().toPlainString() + "\",\"quantity\":" + quantity + "}");
        return new OrderPlacement(saved, false);
    }
    public Page<Order> listForAccount(long accountId, OrderStatus status, int page) {
        if (!accountRepository.existsById(accountId)) throw new ResourceNotFoundException("Account " + accountId + " was not found");
        return orderRepository.findByAccountIdAndOptionalStatus(accountId, status, PageRequest.of(page, 20, Sort.by(Sort.Direction.DESC, "createdAt")));
    }
    public Order get(long id) { return orderRepository.findDetailedById(id).orElseThrow(() -> new ResourceNotFoundException("Order " + id + " was not found")); }
    @Transactional public Order cancelOrder(long id) {
        Order order = get(id); OrderStatus oldStatus = order.getStatus(); long remainder = order.cancel();
        if (order.getSide() == Side.BUY) order.getAccount().releaseCash(order.getPrice().multiply(BigDecimal.valueOf(remainder)));
        else holdingRepository.findByAccountIdAndStockId(order.getAccount().getId(), order.getStock().getId()).orElseThrow(() -> new ResourceNotFoundException("Holding was not found")).releaseShares(remainder);
        Order saved = orderRepository.save(order); auditService.record("ORDER", saved.getId(), "CANCELLED", "{\"status\":\"" + oldStatus + "\"}", "{\"status\":\"CANCELLED\",\"releasedQuantity\":" + remainder + "}"); return saved;
    }
}
