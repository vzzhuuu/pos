package com.vince.pos.sales;

import com.vince.pos.payments.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface SaleItemRepository extends JpaRepository<SaleItem, Long> {

    @Query("SELECT si.product.name, SUM(si.quantity), SUM(si.subtotal) FROM SaleItem si " +
            "WHERE si.sale.date BETWEEN :start AND :end " +
            "AND si.sale.status = com.vince.pos.shared.DocumentStatus.POSTED " +
            "GROUP BY si.product.id, si.product.name")
    List<Object[]> getSalesByProduct(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("SELECT si.product.id, SUM(si.quantity * si.conversionFactor) FROM SaleItem si " +
            "WHERE si.sale.date BETWEEN :start AND :end " +
            "AND si.sale.status = com.vince.pos.shared.DocumentStatus.POSTED " +
            "GROUP BY si.product.id")
    List<Object[]> getQuantitySoldByProduct(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    // Units of one product sold in a period, in base units (null when nothing was sold)
    @Query("SELECT SUM(si.quantity * si.conversionFactor) FROM SaleItem si " +
            "WHERE si.product.id = :productId AND si.sale.date BETWEEN :start AND :end " +
            "AND si.sale.status = com.vince.pos.shared.DocumentStatus.POSTED")
    Long quantitySoldOfProduct(@Param("productId") Long productId,
                               @Param("start") LocalDateTime start,
                               @Param("end") LocalDateTime end);

    @Query("SELECT si FROM SaleItem si " +
            "WHERE si.product.id = :productId AND si.sale.customer.id = :customerId " +
            "AND si.sale.status = com.vince.pos.shared.DocumentStatus.POSTED " +
            "ORDER BY si.sale.date DESC")
    List<SaleItem> getPriceHistoryByProductAndCustomer(@Param("productId") Long productId, @Param("customerId") Long customerId);

    @Query("SELECT si.product.name, SUM(si.quantity), SUM(si.subtotal), SUM(si.cost), si.product.id " +
            "FROM SaleItem si " +
            "WHERE si.sale.date BETWEEN :start AND :end " +
            "AND si.sale.status = com.vince.pos.shared.DocumentStatus.POSTED " +
            "GROUP BY si.product.id, si.product.name")
    List<Object[]> getProfitByProduct(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    List<SaleItem> findBySaleId(Long saleId);

    @Query("SELECT si.product.category.name, SUM(si.quantity), SUM(si.subtotal), SUM(si.cost), si.product.category.id " +
            "FROM SaleItem si " +
            "WHERE si.sale.date BETWEEN :start AND :end " +
            "AND si.sale.status = com.vince.pos.shared.DocumentStatus.POSTED " +
            "GROUP BY si.product.category.id, si.product.category.name")
    List<Object[]> getProfitByCategory(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("SELECT si.sale.customer.name, SUM(si.quantity), SUM(si.subtotal), SUM(si.cost), si.sale.customer.id " +
            "FROM SaleItem si " +
            "WHERE si.sale.date BETWEEN :start AND :end " +
            "AND si.sale.status = com.vince.pos.shared.DocumentStatus.POSTED " +
            "AND si.sale.customer IS NOT NULL " +
            "GROUP BY si.sale.customer.id, si.sale.customer.name")
    List<Object[]> getProfitByCustomer(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("SELECT p.id, p.name, COALESCE(SUM(si.quantity), 0) FROM Product p " +
            "LEFT JOIN SaleItem si ON si.product.id = p.id AND si.sale.date BETWEEN :start AND :end " +
            "AND si.sale.status = com.vince.pos.shared.DocumentStatus.POSTED " +
            "GROUP BY p.id " +
            "ORDER BY COALESCE(SUM(si.quantity), 0) ASC")
    List<Object[]> getProductSalesVolume(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("SELECT si FROM SaleItem si " +
            "LEFT JOIN si.batch b " +
            "LEFT JOIN b.purchaseItem pi " +
            "WHERE si.sale.date BETWEEN :start AND :end " +
            "AND si.sale.status = com.vince.pos.shared.DocumentStatus.POSTED " +
            "AND (:customerId IS NULL OR si.sale.customer.id = :customerId) " +
            "AND (:productId IS NULL OR si.product.id = :productId) " +
            "AND (:categoryId IS NULL OR si.product.category.id = :categoryId) " +
            "AND (:supplierId IS NULL OR b.supplier.id = :supplierId) " +
            "AND (:isTaxed IS NULL OR " +
            "(:isTaxed = true AND pi.tax > 0) OR " +
            "(:isTaxed = false AND (pi.tax = 0 OR pi IS NULL))) " +
            "AND (:paymentStatus IS NULL OR si.sale.paymentStatus = :paymentStatus)")
    List<SaleItem> getFilteredSaleItemsFull(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            @Param("customerId") Long customerId,
            @Param("productId") Long productId,
            @Param("categoryId") Long categoryId,
            @Param("supplierId") Long supplierId,
            @Param("isTaxed") Boolean isTaxed,
            @Param("paymentStatus") PaymentStatus paymentStatus
    );
}