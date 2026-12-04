package com.example.tradeorder.matching;

import com.example.tradeorder.trade.Trade;
import org.springframework.stereotype.Component;

@Component
public class NoopSettlementService implements SettlementService {
    @Override public void settle(Trade trade) {
        // Settlement is deliberately deferred to Phase 4.
    }
}
