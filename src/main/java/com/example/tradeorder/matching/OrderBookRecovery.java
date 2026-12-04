package com.example.tradeorder.matching;

import com.example.tradeorder.order.Order;
import com.example.tradeorder.order.OrderRepository;
import com.example.tradeorder.stock.Stock;
import com.example.tradeorder.stock.StockRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
public class OrderBookRecovery implements ApplicationRunner {
    private final StockRepository stockRepository;
    private final OrderRepository orderRepository;
    private final MatchingEngine matchingEngine;

    public OrderBookRecovery(StockRepository stockRepository, OrderRepository orderRepository, MatchingEngine matchingEngine) {
        this.stockRepository = stockRepository;
        this.orderRepository = orderRepository;
        this.matchingEngine = matchingEngine;
    }

    @Override
    @Transactional(readOnly = true)
    public void run(ApplicationArguments args) {
        for (Stock stock : stockRepository.findAll()) rebuild(stock.getId());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void rebuildStock(long stockId) {
        rebuild(stockId);
    }

    public void rebuildAll() {
        for (Stock stock : stockRepository.findAll()) rebuild(stock.getId());
    }

    private void rebuild(long stockId) {
        List<BookOrder> open = orderRepository.findOpenByStockId(stockId).stream().map(this::toBookOrder).toList();
        matchingEngine.replaceStockOrders(stockId, open);
    }

    private BookOrder toBookOrder(Order order) {
        return new BookOrder(order.getId(), order.getAccount().getId(), order.getPrice(),
                order.getQuantity() - order.getFilledQuantity(), order.getCreatedAt(),
                order.getSide() == com.example.tradeorder.order.Side.BUY ? BookSide.BUY : BookSide.SELL);
    }
}
