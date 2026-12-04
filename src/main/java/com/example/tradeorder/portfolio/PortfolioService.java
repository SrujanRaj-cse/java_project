package com.example.tradeorder.portfolio;

import com.example.tradeorder.account.AccountRepository;
import com.example.tradeorder.common.ResourceNotFoundException;
import com.example.tradeorder.trade.Trade;
import com.example.tradeorder.trade.TradeRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class PortfolioService {
    private final HoldingRepository holdingRepository; private final TradeRepository tradeRepository; private final AccountRepository accountRepository;
    public PortfolioService(HoldingRepository h, TradeRepository t, AccountRepository a) { holdingRepository=h; tradeRepository=t; accountRepository=a; }
    public List<Holding> holdings(long accountId) { requireAccount(accountId); return holdingRepository.findByAccountId(accountId); }
    public Page<Trade> trades(long accountId, Instant from, Instant to, int page) {
        requireAccount(accountId); if (from.isAfter(to)) throw new IllegalArgumentException("from must be before or equal to to");
        return tradeRepository.findByAccountAndExecutedAtBetween(accountId, from, to, PageRequest.of(page, 20, Sort.by(Sort.Direction.DESC, "executedAt")));
    }
    private void requireAccount(long id) { if (!accountRepository.existsById(id)) throw new ResourceNotFoundException("Account " + id + " was not found"); }
}
