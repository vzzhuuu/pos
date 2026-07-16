package com.vince.pos.repository;

import java.time.LocalDateTime;
import java.util.List;
import com.vince.pos.model.ProductBatch;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductBatchRepository extends JpaRepository<ProductBatch, Long> {
    List<ProductBatch> findByProductIdAndQuantityRemainingGreaterThanOrderByPurchaseDateAsc(Long productId, int quantityRemaining);
    List<ProductBatch> findByExpiryDateBeforeAndQuantityRemainingGreaterThan(LocalDateTime cutoff, int quantity);
}
