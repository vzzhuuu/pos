package com.vince.pos.inventory;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductBatchRepository extends JpaRepository<ProductBatch, Long> {
    List<ProductBatch> findByProductIdAndQuantityRemainingGreaterThanOrderByPurchaseDateAsc(Long productId, int quantityRemaining);
    List<ProductBatch> findByExpiryDateBeforeAndQuantityRemainingGreaterThan(LocalDateTime cutoff, int quantity);
}
