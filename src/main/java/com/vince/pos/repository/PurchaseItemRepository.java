package com.vince.pos.repository;

import com.vince.pos.model.PurchaseItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface PurchaseItemRepository extends JpaRepository<PurchaseItem, Long> {

    @Query("SELECT pi FROM PurchaseItem pi " +
            "WHERE pi.product.id = :productId AND pi.purchase.supplier.id = :supplierId " +
            "ORDER BY pi.purchase.date DESC")
    List<PurchaseItem> getPriceHistoryByProductAndSupplier(@Param("productId") Long productId, @Param("supplierId") Long supplierId);
}
