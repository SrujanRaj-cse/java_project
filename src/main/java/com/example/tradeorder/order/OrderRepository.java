package com.example.tradeorder.order;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    @Query("select o from Order o where o.stock.id = :stockId " +
            "and o.status in (com.example.tradeorder.order.OrderStatus.NEW, " +
            "com.example.tradeorder.order.OrderStatus.PARTIALLY_FILLED) " +
            "order by o.createdAt asc, o.id asc")
    java.util.List<Order> findOpenByStockId(@Param("stockId") Long stockId);

    @Query("select o from Order o where o.account.id = :accountId " +
            "and (:status is null or o.status = :status)")
    @EntityGraph(attributePaths = {"account", "stock"})
    Page<Order> findByAccountIdAndOptionalStatus(@Param("accountId") Long accountId,
                                                  @Param("status") OrderStatus status,
                                                  Pageable pageable);

    Optional<Order> findByAccountIdAndIdempotencyKey(Long accountId, String idempotencyKey);

    @EntityGraph(attributePaths = {"account", "stock"})
    Optional<Order> findDetailedById(Long id);
}
