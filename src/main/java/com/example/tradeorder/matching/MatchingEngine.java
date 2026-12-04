package com.example.tradeorder.matching;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

/** In-memory price-time-priority index. It has no Spring or persistence dependency. */
public final class MatchingEngine {
    private static final Comparator<OrderPriority> TIME_PRIORITY = Comparator.comparing(OrderPriority::createdAt).thenComparingLong(OrderPriority::orderId);
    private final Map<Long, StockBook> books = new ConcurrentHashMap<>();
    private final Map<Long, ReentrantLock> stockLocks = new ConcurrentHashMap<>();

    public Lock lockForStock(long stockId) { return stockLocks.computeIfAbsent(stockId, ignored -> new ReentrantLock()); }

    public void addRestingOrder(long stockId, BookOrder order) {
        StockBook book = books.computeIfAbsent(stockId, ignored -> new StockBook());
        synchronized (book) { add(book, order); }
    }

    public boolean cancelOrder(long stockId, long orderId) {
        StockBook book = books.get(stockId);
        if (book == null) return false;
        synchronized (book) {
            Location location = book.locations.remove(orderId);
            if (location == null) return false;
            NavigableMap<OrderPriority, BookOrder> level = levels(book, location.side).get(location.price);
            if (level != null) {
                level.remove(location.priority);
                if (level.isEmpty()) levels(book, location.side).remove(location.price);
            }
            return true;
        }
    }

    public MatchResult matchIncoming(long stockId, BookOrder incoming) {
        StockBook book = books.computeIfAbsent(stockId, ignored -> new StockBook());
        synchronized (book) {
            return match(book, incoming);
        }
    }

    /** Computes fills against a private copy so callers can persist them before changing the live book. */
    public MatchResult previewMatch(long stockId, BookOrder incoming) {
        StockBook live = books.computeIfAbsent(stockId, ignored -> new StockBook());
        StockBook copy = new StockBook();
        synchronized (live) {
            for (BookOrder order : orders(live)) add(copy, order);
        }
        return match(copy, incoming);
    }

    public boolean hasStockBook(long stockId) { return books.containsKey(stockId); }

    public OrderBookDepth depth(long stockId, int maxLevels) {
        if (maxLevels <= 0) throw new IllegalArgumentException("maxLevels must be positive");
        StockBook book = books.get(stockId);
        if (book == null) return new OrderBookDepth(List.of(), List.of());
        synchronized (book) { return new OrderBookDepth(snapshot(book.bids, maxLevels), snapshot(book.asks, maxLevels)); }
    }

    public void replaceStockOrders(long stockId, Collection<BookOrder> openOrders) {
        StockBook replacement = new StockBook();
        for (BookOrder order : openOrders) add(replacement, order);
        StockBook existing = books.get(stockId);
        if (existing == null) books.put(stockId, replacement);
        else synchronized (existing) {
            existing.bids.clear(); existing.asks.clear(); existing.locations.clear();
            existing.bids.putAll(replacement.bids); existing.asks.putAll(replacement.asks); existing.locations.putAll(replacement.locations);
        }
    }

    public void clearStock(long stockId) { books.remove(stockId); }

    private void add(StockBook book, BookOrder order) {
        if (book.locations.containsKey(order.orderId())) throw new IllegalArgumentException("Duplicate order id " + order.orderId());
        OrderPriority priority = new OrderPriority(order.createdAt(), order.orderId());
        NavigableMap<BigDecimal, NavigableMap<OrderPriority, BookOrder>> side = levels(book, order.side());
        NavigableMap<OrderPriority, BookOrder> level = side.computeIfAbsent(order.price(), ignored -> new TreeMap<>(TIME_PRIORITY));
        level.put(priority, order);
        book.locations.put(order.orderId(), new Location(order.side(), order.price(), priority));
    }

    private MatchResult match(StockBook book, BookOrder incoming) {
        if (book.locations.containsKey(incoming.orderId())) throw new IllegalArgumentException("Order is already in this stock book");
        long remaining = incoming.remainingQuantity();
        List<MatchTrade> trades = new ArrayList<>();
        NavigableMap<BigDecimal, NavigableMap<OrderPriority, BookOrder>> opposing = incoming.side() == BookSide.BUY ? book.asks : book.bids;
        List<BigDecimal> prices = new ArrayList<>(opposing.keySet());
        for (BigDecimal price : prices) {
            if (remaining == 0 || !crosses(incoming, price)) break;
            NavigableMap<OrderPriority, BookOrder> level = opposing.get(price);
            if (level == null) continue;
            List<Map.Entry<OrderPriority, BookOrder>> restingOrders = new ArrayList<>(level.entrySet());
            for (Map.Entry<OrderPriority, BookOrder> entry : restingOrders) {
                if (remaining == 0) break;
                BookOrder resting = level.get(entry.getKey());
                // Self-trade policy: skip this resting order and leave it in the book.
                if (resting == null || resting.accountId() == incoming.accountId()) continue;
                long traded = Math.min(remaining, resting.remainingQuantity());
                long restingRemaining = resting.remainingQuantity() - traded;
                remaining -= traded;
                long buyId = incoming.side() == BookSide.BUY ? incoming.orderId() : resting.orderId();
                long sellId = incoming.side() == BookSide.SELL ? incoming.orderId() : resting.orderId();
                trades.add(new MatchTrade(buyId, sellId, resting.price(), traded));
                if (restingRemaining == 0) { level.remove(entry.getKey()); book.locations.remove(resting.orderId()); }
                else level.put(entry.getKey(), resting.withRemainingQuantity(restingRemaining));
            }
            if (level.isEmpty()) opposing.remove(price);
        }
        long filled = incoming.remainingQuantity() - remaining;
        if (remaining > 0) add(book, incoming.withRemainingQuantity(remaining));
        return new MatchResult(trades, filled, remaining);
    }

    private List<BookOrder> orders(StockBook book) {
        List<BookOrder> all = new ArrayList<>();
        book.bids.values().forEach(level -> all.addAll(level.values()));
        book.asks.values().forEach(level -> all.addAll(level.values()));
        return all;
    }

    private List<PriceLevel> snapshot(NavigableMap<BigDecimal, NavigableMap<OrderPriority, BookOrder>> side, int maxLevels) {
        List<PriceLevel> result = new ArrayList<>(Math.min(maxLevels, side.size()));
        for (Map.Entry<BigDecimal, NavigableMap<OrderPriority, BookOrder>> entry : side.entrySet()) {
            if (result.size() == maxLevels) break;
            long total = 0;
            for (BookOrder order : entry.getValue().values()) total = Math.addExact(total, order.remainingQuantity());
            result.add(new PriceLevel(entry.getKey(), total, entry.getValue().size()));
        }
        return result;
    }

    private boolean crosses(BookOrder incoming, BigDecimal restingPrice) {
        return incoming.side() == BookSide.BUY ? incoming.price().compareTo(restingPrice) >= 0 : incoming.price().compareTo(restingPrice) <= 0;
    }

    private NavigableMap<BigDecimal, NavigableMap<OrderPriority, BookOrder>> levels(StockBook book, BookSide side) { return side == BookSide.BUY ? book.bids : book.asks; }

    private static final class StockBook {
        private final NavigableMap<BigDecimal, NavigableMap<OrderPriority, BookOrder>> bids = new TreeMap<>(Comparator.reverseOrder());
        private final NavigableMap<BigDecimal, NavigableMap<OrderPriority, BookOrder>> asks = new TreeMap<>();
        private final Map<Long, Location> locations = new HashMap<>();
    }
    private record OrderPriority(Instant createdAt, long orderId) {}
    private record Location(BookSide side, BigDecimal price, OrderPriority priority) {}
}
