package com.example.tradeorder.trade;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface TradeRepository extends JpaRepository<Trade, Long> {

    @Query("select t from Trade t where (t.buyOrder.account.id = :accountId " +
            "or t.sellOrder.account.id = :accountId) and t.executedAt between :from and :to")
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"stock", "buyOrder", "sellOrder"})
    Page<Trade> findByAccountAndExecutedAtBetween(@Param("accountId") Long accountId,
                                                  @Param("from") Instant from,
                                                  @Param("to") Instant to,
                                                  Pageable pageable);
}
