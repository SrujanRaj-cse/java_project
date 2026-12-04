package com.example.tradeorder.stock;

import org.springframework.web.bind.annotation.*;
import java.util.List;
import com.example.tradeorder.matching.MatchingEngine;
import com.example.tradeorder.matching.OrderBookDepth;

@RestController @RequestMapping("/api/v1/stocks")
public class StockController {
    private final StockService service;
    private final MatchingEngine matchingEngine;
    public StockController(StockService service, MatchingEngine matchingEngine) { this.service=service; this.matchingEngine=matchingEngine; }
    @GetMapping public List<StockResponse> list() { return service.list().stream().map(StockMapper::toResponse).toList(); }
    @GetMapping("/{symbol}") public StockResponse get(@PathVariable String symbol) { return StockMapper.toResponse(service.getBySymbol(symbol)); }
    @GetMapping("/{symbol}/orderbook")
    public StockOrderBookResponse orderBook(@PathVariable String symbol) {
        var stock = service.getBySymbol(symbol);
        return new StockOrderBookResponse(stock.getSymbol(), matchingEngine.depth(stock.getId(), 10));
    }
}
