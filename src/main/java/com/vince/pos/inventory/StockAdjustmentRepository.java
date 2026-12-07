package com.vince.pos.inventory;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockAdjustmentRepository extends JpaRepository<StockAdjustment, Long> {

    // One page of a product's adjustments, newest first. The graph loads the user, batch and
    // supplier in the same query, so nothing is left as a placeholder (the debts bug).
    @EntityGraph(attributePaths = {"user", "batch", "batch.supplier"})
    Page<StockAdjustment> findByProductIdOrderByDateDescIdDesc(Long productId, Pageable pageable);
}