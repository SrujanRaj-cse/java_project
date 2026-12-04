package com.example.tradeorder.portfolio;

import com.example.tradeorder.account.AccountService;
import com.example.tradeorder.stock.StockService;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@Profile("dev")
public class DevHoldingSeedService {
    private final AccountService accounts;
    private final StockService stocks;
    private final HoldingRepository holdings;

    public DevHoldingSeedService(AccountService accounts, StockService stocks, HoldingRepository holdings) {
        this.accounts = accounts;
        this.stocks = stocks;
        this.holdings = holdings;
    }

    @Transactional
    public Holding seed(long accountId, SeedHoldingRequest request) {
        var account = accounts.get(accountId);
        var stock = stocks.getBySymbol(request.symbol().trim().toUpperCase());
        if (holdings.findByAccountIdAndStockId(accountId, stock.getId()).isPresent()) {
            throw new HoldingSeedConflictException("A holding for " + stock.getSymbol() + " already exists");
        }
        Instant now = Instant.now();
        return holdings.save(new Holding(account, stock, request.quantity(), 0,
                request.averageCost(), now, now));
    }
}
