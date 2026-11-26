package com.vince.pos.purchasing;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface PurchaseItemRepository extends JpaRepository<PurchaseItem, Long> {

    @Query("SELECT pi FROM PurchaseItem pi " +
            "WHERE pi.product.id = :productId AND pi.purchase.supplier.id = :supplierId " +
            "AND pi.purchase.status = com.vince.pos.shared.DocumentStatus.POSTED " +
            "ORDER BY pi.purchase.date DESC")
    List<PurchaseItem> getPriceHistoryByProductAndSupplier(@Param("productId") Long productId, @Param("supplierId") Long supplierId);

    @Query("SELECT pi.product.name, pi.purchase.supplier.name, pi.buyPrice, pi.purchase.date " +
            "FROM PurchaseItem pi " +
            "WHERE pi.product.id = :productId " +
            "AND pi.purchase.status = com.vince.pos.shared.DocumentStatus.POSTED " +
            "ORDER BY pi.purchase.date ASC")
    List<Object[]> getPurchasePriceHistory(@Param("productId") Long productId);

    List<PurchaseItem> findByPurchaseId(Long purchaseId);
}
