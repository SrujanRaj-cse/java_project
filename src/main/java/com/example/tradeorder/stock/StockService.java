package com.example.tradeorder.stock;

import com.example.tradeorder.common.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class StockService {
    private final StockRepository repository;
    public StockService(StockRepository repository) { this.repository = repository; }
    public List<Stock> list() { return repository.findAll(); }
    public Stock getBySymbol(String symbol) { return repository.findBySymbol(symbol).orElseThrow(() -> new ResourceNotFoundException("Stock " + symbol + " was not found")); }
}
