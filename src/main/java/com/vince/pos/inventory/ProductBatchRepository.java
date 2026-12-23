package com.vince.pos.inventory;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductBatchRepository extends JpaRepository<ProductBatch, Long> {
    List<ProductBatch> findByProductIdAndQuantityRemainingGreaterThanOrderByPurchaseDateAsc(Long productId, int quantityRemaining);
    List<ProductBatch> findByExpiryDateBeforeAndQuantityRemainingGreaterThan(LocalDateTime cutoff, int quantity);

    @Query("SELECT b FROM ProductBatch b " +
            "WHERE b.product.id = :productId AND b.quantityRemaining > 0 " +
            "AND (b.expiryDate IS NULL OR b.expiryDate > :now) " +
            "ORDER BY b.expiryDate ASC NULLS LAST, b.purchaseDate ASC")
    List<ProductBatch> findSellableBatchesFefo(@Param("productId") Long productId,
                                               @Param("now") LocalDateTime now);

    // Batches of one product that still have stock, earliest expiry first (no expiry last)
    @Query("SELECT b FROM ProductBatch b " +
            "WHERE b.product.id = :productId AND b.quantityRemaining > 0 " +
            "ORDER BY b.expiryDate ASC NULLS LAST, b.purchaseDate ASC")
    List<ProductBatch> findInStockBatches(@Param("productId") Long productId);

    List<ProductBatch> findByPurchaseItemId(Long purchaseItemId);

    // Batches with stock left, oldest purchase first (same moment: lowest id first)
    List<ProductBatch> findByProductIdAndQuantityRemainingGreaterThanOrderByPurchaseDateAscIdAsc(Long productId, int quantityRemaining);

    // The most recent purchase of a product, even if that batch is sold out
    Optional<ProductBatch> findFirstByProductIdOrderByPurchaseDateDescIdDesc(Long productId);
}
