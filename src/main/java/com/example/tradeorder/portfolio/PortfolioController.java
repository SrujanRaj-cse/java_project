package com.example.tradeorder.portfolio;

import com.example.tradeorder.trade.TradeMapper;
import com.example.tradeorder.trade.TradeResponse;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.util.List;

@RestController @RequestMapping("/api/v1/accounts/{accountId}")
public class PortfolioController {
    private final PortfolioService service; public PortfolioController(PortfolioService service) { this.service=service; }
    @GetMapping("/portfolio") public List<HoldingResponse> holdings(@PathVariable long accountId) { return service.holdings(accountId).stream().map(HoldingMapper::toResponse).toList(); }
    @GetMapping("/trades") public Page<TradeResponse> trades(@PathVariable long accountId, @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) Instant from, @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) Instant to, @RequestParam(defaultValue="0") @Min(0) int page) {
        Instant end=to==null?Instant.now():to; Instant start=from==null?Instant.EPOCH:from; return service.trades(accountId,start,end,page).map(TradeMapper::toResponse);
    }
}
