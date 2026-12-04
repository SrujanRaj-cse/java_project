package com.example.tradeorder.matching;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MatchingEngineTest {
    private static final long STOCK = 1L;
    private final MatchingEngine engine = new MatchingEngine();
    private final Instant base = Instant.parse("2026-01-01T10:00:00Z");

    @Test void nonCrossingOrderRestsWithoutTrade() {
        engine.addRestingOrder(STOCK, order(1, 10, "101", 2, 0, BookSide.SELL));
        MatchResult result = engine.matchIncoming(STOCK, order(2, 11, "100", 3, 1, BookSide.BUY));
        assertThat(result.trades()).isEmpty();
        assertThat(engine.depth(STOCK, 10).bids()).extracting(PriceLevel::quantity).containsExactly(3L);
    }

    @Test void exactMatchConsumesBothOrders() {
        engine.addRestingOrder(STOCK, order(1, 10, "100", 2, 0, BookSide.SELL));
        MatchResult result = engine.matchIncoming(STOCK, order(2, 11, "100", 2, 1, BookSide.BUY));
        assertThat(result.trades()).containsExactly(new MatchTrade(2, 1, bd("100"), 2));
        assertThat(result.remainingQuantity()).isZero();
        assertThat(engine.depth(STOCK, 10).asks()).isEmpty();
    }

    @Test void partiallyFillsIncomingAndRestsItsRemainder() {
        engine.addRestingOrder(STOCK, order(1, 10, "99", 2, 0, BookSide.SELL));
        MatchResult result = engine.matchIncoming(STOCK, order(2, 11, "100", 5, 1, BookSide.BUY));
        assertThat(result.filledQuantity()).isEqualTo(2);
        assertThat(result.remainingQuantity()).isEqualTo(3);
        assertThat(engine.depth(STOCK, 10).bids()).extracting(PriceLevel::quantity).containsExactly(3L);
    }

    @Test void partiallyFillsRestingOrder() {
        engine.addRestingOrder(STOCK, order(1, 10, "101", 5, 0, BookSide.SELL));
        MatchResult result = engine.matchIncoming(STOCK, order(2, 11, "102", 2, 1, BookSide.BUY));
        assertThat(result.trades()).hasSize(1);
        assertThat(engine.depth(STOCK, 10).asks()).extracting(PriceLevel::quantity).containsExactly(3L);
    }

    @Test void choosesBestPriceAcrossMultipleAskLevels() {
        engine.addRestingOrder(STOCK, order(1, 10, "103", 1, 0, BookSide.SELL));
        engine.addRestingOrder(STOCK, order(2, 12, "101", 1, 1, BookSide.SELL));
        engine.addRestingOrder(STOCK, order(3, 13, "102", 1, 2, BookSide.SELL));
        MatchResult result = engine.matchIncoming(STOCK, order(4, 20, "103", 3, 3, BookSide.BUY));
        assertThat(result.trades()).extracting(MatchTrade::sellOrderId).containsExactly(2L, 3L, 1L);
    }

    @Test void keepsFifoWithinOnePriceLevel() {
        engine.addRestingOrder(STOCK, order(1, 10, "100", 1, 2, BookSide.SELL));
        engine.addRestingOrder(STOCK, order(2, 11, "100", 1, 1, BookSide.SELL));
        MatchResult result = engine.matchIncoming(STOCK, order(3, 12, "100", 2, 3, BookSide.BUY));
        assertThat(result.trades()).extracting(MatchTrade::sellOrderId).containsExactly(2L, 1L);
    }

    @Test void usesRestingOrderPriceForPriceImprovement() {
        engine.addRestingOrder(STOCK, order(1, 10, "95.2500", 1, 0, BookSide.SELL));
        MatchResult result = engine.matchIncoming(STOCK, order(2, 11, "100", 1, 1, BookSide.BUY));
        assertThat(result.trades().get(0).price()).isEqualByComparingTo("95.2500");
    }

    @Test void cancellationRemovesOnlyRequestedOrderFromMiddleOfLevel() {
        engine.addRestingOrder(STOCK, order(1, 10, "100", 1, 0, BookSide.BUY));
        engine.addRestingOrder(STOCK, order(2, 11, "100", 2, 1, BookSide.BUY));
        engine.addRestingOrder(STOCK, order(3, 12, "100", 3, 2, BookSide.BUY));
        assertThat(engine.cancelOrder(STOCK, 2)).isTrue();
        assertThat(engine.depth(STOCK, 10).bids()).containsExactly(new PriceLevel(bd("100"), 4, 2));
    }

    @Test void cancellingUnknownOrderReturnsFalse() {
        assertThat(engine.cancelOrder(STOCK, 999)).isFalse();
    }

    @Test void equalPricesAreMarketable() {
        engine.addRestingOrder(STOCK, order(1, 10, "100", 1, 0, BookSide.SELL));
        assertThat(engine.matchIncoming(STOCK, order(2, 11, "100", 1, 1, BookSide.BUY)).trades()).hasSize(1);
    }

    @Test void selfTradeSkipsAndKeepsRestingOrder() {
        engine.addRestingOrder(STOCK, order(1, 10, "99", 1, 0, BookSide.SELL));
        engine.addRestingOrder(STOCK, order(2, 11, "99", 1, 1, BookSide.SELL));
        MatchResult result = engine.matchIncoming(STOCK, order(3, 10, "100", 1, 2, BookSide.BUY));
        assertThat(result.trades()).extracting(MatchTrade::sellOrderId).containsExactly(2L);
        assertThat(engine.depth(STOCK, 10).asks()).containsExactly(new PriceLevel(bd("99"), 1, 1));
    }

    @Test void depthAggregatesQuantitiesAtEachPrice() {
        engine.addRestingOrder(STOCK, order(1, 10, "99", 2, 0, BookSide.BUY));
        engine.addRestingOrder(STOCK, order(2, 11, "99.0", 3, 1, BookSide.BUY));
        assertThat(engine.depth(STOCK, 10).bids()).containsExactly(new PriceLevel(bd("99"), 5, 2));
    }

    @Test void depthSortsBidsDescendingAndAsksAscending() {
        engine.addRestingOrder(STOCK, order(1, 10, "98", 1, 0, BookSide.BUY));
        engine.addRestingOrder(STOCK, order(2, 11, "101", 1, 0, BookSide.SELL));
        engine.addRestingOrder(STOCK, order(3, 12, "100", 1, 0, BookSide.SELL));
        engine.addRestingOrder(STOCK, order(4, 13, "99", 1, 0, BookSide.BUY));
        assertThat(engine.depth(STOCK, 10).bids()).extracting(PriceLevel::price).containsExactly(bd("99"), bd("98"));
        assertThat(engine.depth(STOCK, 10).asks()).extracting(PriceLevel::price).containsExactly(bd("100"), bd("101"));
    }

    @Test void equalTimestampUsesOrderIdAsStableTieBreaker() {
        engine.addRestingOrder(STOCK, order(9, 10, "100", 1, 0, BookSide.SELL));
        engine.addRestingOrder(STOCK, order(4, 11, "100", 1, 0, BookSide.SELL));
        MatchResult result = engine.matchIncoming(STOCK, order(20, 12, "100", 2, 1, BookSide.BUY));
        assertThat(result.trades()).extracting(MatchTrade::sellOrderId).containsExactly(4L, 9L);
    }

    @Test void duplicateOrderIdsAreRejected() {
        engine.addRestingOrder(STOCK, order(1, 10, "100", 1, 0, BookSide.BUY));
        assertThatThrownBy(() -> engine.addRestingOrder(STOCK, order(1, 11, "101", 1, 1, BookSide.BUY)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test void sellIncomingMatchesHighestBidFirst() {
        engine.addRestingOrder(STOCK, order(1, 10, "99", 1, 0, BookSide.BUY));
        engine.addRestingOrder(STOCK, order(2, 11, "101", 1, 1, BookSide.BUY));
        engine.addRestingOrder(STOCK, order(3, 12, "100", 1, 2, BookSide.BUY));
        MatchResult result = engine.matchIncoming(STOCK, order(4, 20, "98", 3, 3, BookSide.SELL));
        assertThat(result.trades()).extracting(MatchTrade::buyOrderId).containsExactly(2L, 3L, 1L);
    }

    @Test void depthReturnsAtMostRequestedNumberOfPriceLevels() {
        for (int i = 1; i <= 12; i++) engine.addRestingOrder(STOCK, order(i, i + 100, Integer.toString(200 - i), 1, i, BookSide.BUY));
        assertThat(engine.depth(STOCK, 10).bids()).hasSize(10);
        assertThat(engine.depth(STOCK, 10).bids().get(0).price()).isEqualByComparingTo("199");
    }

    @Test void canCancelIncomingRemainderAfterItRests() {
        MatchResult result = engine.matchIncoming(STOCK, order(1, 10, "100", 2, 0, BookSide.BUY));
        assertThat(result.remainingQuantity()).isEqualTo(2);
        assertThat(engine.cancelOrder(STOCK, 1)).isTrue();
        assertThat(engine.depth(STOCK, 10).bids()).isEmpty();
    }

    private BookOrder order(long id, long account, String price, long qty, int seconds, BookSide side) {
        return new BookOrder(id, account, bd(price), qty, base.plusSeconds(seconds), side);
    }

    private BigDecimal bd(String value) { return new BigDecimal(value); }
}
