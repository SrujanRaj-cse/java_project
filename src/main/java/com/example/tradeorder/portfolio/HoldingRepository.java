package com.example.tradeorder.portfolio;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HoldingRepository extends JpaRepository<Holding, Long> {
    Optional<Holding> findByAccountIdAndStockId(Long accountId, Long stockId);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "stock")
    List<Holding> findByAccountId(Long accountId);
}
