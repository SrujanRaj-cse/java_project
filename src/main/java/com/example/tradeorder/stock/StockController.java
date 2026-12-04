package com.example.tradeorder.stock;

import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController @RequestMapping("/api/v1/stocks")
public class StockController {
    private final StockService service; public StockController(StockService service) { this.service=service; }
    @GetMapping public List<StockResponse> list() { return service.list().stream().map(StockMapper::toResponse).toList(); }
    @GetMapping("/{symbol}") public StockResponse get(@PathVariable String symbol) { return StockMapper.toResponse(service.getBySymbol(symbol)); }
}
