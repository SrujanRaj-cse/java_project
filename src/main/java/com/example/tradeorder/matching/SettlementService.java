package com.example.tradeorder.matching;

import com.example.tradeorder.trade.Trade;
import java.util.List;

public interface SettlementService {
    void lockAccounts(List<Long> accountIds);
    void settle(List<Trade> trades);
}
