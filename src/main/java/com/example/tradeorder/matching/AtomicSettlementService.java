package com.example.tradeorder.matching;

import com.example.tradeorder.account.Account;
import com.example.tradeorder.account.AccountRepository;
import com.example.tradeorder.portfolio.Holding;
import com.example.tradeorder.portfolio.HoldingRepository;
import com.example.tradeorder.trade.Trade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class AtomicSettlementService implements SettlementService {
    private final AccountRepository accountRepository;
    private final HoldingRepository holdingRepository;

    public AtomicSettlementService(AccountRepository accountRepository, HoldingRepository holdingRepository) {
        this.accountRepository = accountRepository;
        this.holdingRepository = holdingRepository;
    }

    /** Locks every participant before any cash or share reservation is mutated. */
    @Override
    @Transactional
    public void lockAccounts(List<Long> accountIds) {
        List<Long> orderedIds = accountIds.stream().distinct().sorted().toList();
        if (!orderedIds.isEmpty()) accountRepository.findAllForSettlement(orderedIds);
    }

    /** Uses the caller's order transaction so fills, cash, holdings, and trades commit together. */
    @Override
    @Transactional
    public void settle(List<Trade> trades) {
        if (trades.isEmpty()) return;

        List<Long> accountIds = trades.stream()
                .flatMap(trade -> java.util.stream.Stream.of(trade.getBuyOrder().getAccount().getId(),
                        trade.getSellOrder().getAccount().getId()))
                .distinct().sorted().toList();
        Map<Long, Account> accounts = new HashMap<>();
        accountRepository.findAllForSettlement(accountIds).forEach(account -> accounts.put(account.getId(), account));

        Long stockId = trades.get(0).getStock().getId();
        Map<Long, Holding> holdings = new HashMap<>();
        holdingRepository.findAllForSettlement(accountIds, stockId)
                .forEach(holding -> holdings.put(holding.getAccount().getId(), holding));

        for (Trade trade : trades) {
            long buyAccountId = trade.getBuyOrder().getAccount().getId();
            long sellAccountId = trade.getSellOrder().getAccount().getId();
            if (buyAccountId == sellAccountId) throw new IllegalStateException("Self trades cannot be settled");
            Account buyer = requiredAccount(accounts, buyAccountId);
            Account seller = requiredAccount(accounts, sellAccountId);
            long quantity = trade.getQuantity();
            BigDecimal tradedCash = trade.getPrice().multiply(BigDecimal.valueOf(quantity));
            BigDecimal reservedCash = trade.getBuyOrder().getPrice().multiply(BigDecimal.valueOf(quantity));

            buyer.setCashBalance(buyer.getCashBalance().subtract(tradedCash));
            buyer.releaseCash(reservedCash);
            seller.setCashBalance(seller.getCashBalance().add(tradedCash));

            Holding sellerHolding = holdings.get(sellAccountId);
            if (sellerHolding == null) throw new IllegalStateException("Seller holding was not found");
            sellerHolding.settleSale(quantity);

            Holding buyerHolding = holdings.get(buyAccountId);
            if (buyerHolding == null) {
                buyerHolding = new Holding(buyer, trade.getStock(), quantity, 0, trade.getPrice(), Instant.now(), Instant.now());
                buyerHolding = holdingRepository.save(buyerHolding);
                holdings.put(buyAccountId, buyerHolding);
            } else {
                buyerHolding.applyPurchase(quantity, trade.getPrice());
            }
        }
    }

    private Account requiredAccount(Map<Long, Account> accounts, long id) {
        Account account = accounts.get(id);
        if (account == null) throw new IllegalStateException("Settlement account was not found: " + id);
        return account;
    }
}
