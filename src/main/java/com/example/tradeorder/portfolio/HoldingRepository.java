package com.example.tradeorder.portfolio;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface HoldingRepository extends JpaRepository<Holding, Long> {
    Optional<Holding> findByAccountIdAndStockId(Long accountId, Long stockId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from Holding h where h.account.id = :accountId and h.stock.id = :stockId")
    Optional<Holding> findForUpdate(@Param("accountId") Long accountId, @Param("stockId") Long stockId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from Holding h where h.account.id in :accountIds and h.stock.id = :stockId order by h.account.id")
    List<Holding> findAllForSettlement(@Param("accountIds") List<Long> accountIds, @Param("stockId") Long stockId);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "stock")
    List<Holding> findByAccountId(Long accountId);
}
