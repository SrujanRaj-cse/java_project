package com.example.tradeorder.matching;

import com.example.tradeorder.trade.Trade;

/** Phase 4 will replace this no-op with atomic cash and holdings settlement. */
public interface SettlementService {
    void settle(Trade trade);
}
