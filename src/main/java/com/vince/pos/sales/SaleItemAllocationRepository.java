package com.vince.pos.sales;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface SaleItemAllocationRepository extends JpaRepository<SaleItemAllocation, Long> {
    List<SaleItemAllocation> findBySaleItemId(Long saleItemId);
    List<SaleItemAllocation> findBySaleItemIdOrderByIdDesc(Long saleItemId);
    List<SaleItemAllocation> findByBatchIsNullAndSaleItemProductIdOrderByIdAsc(Long productId);
    List<SaleItemAllocation> findByBatchIsNullOrderByIdAsc();

    @Query("SELECT a.saleItem.product.id, SUM(a.quantity) FROM SaleItemAllocation a " +
            "WHERE a.batch IS NULL AND a.saleItem.sale.date BETWEEN :start AND :end " +
            "AND a.saleItem.sale.status = com.vince.pos.shared.DocumentStatus.POSTED " +
            "GROUP BY a.saleItem.product.id")
    List<Object[]> getPendingUnitsByProduct(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("SELECT a.saleItem.product.category.id, SUM(a.quantity) FROM SaleItemAllocation a " +
            "WHERE a.batch IS NULL AND a.saleItem.sale.date BETWEEN :start AND :end " +
            "AND a.saleItem.sale.status = com.vince.pos.shared.DocumentStatus.POSTED " +
            "GROUP BY a.saleItem.product.category.id")
    List<Object[]> getPendingUnitsByCategory(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("SELECT a.saleItem.sale.customer.id, SUM(a.quantity) FROM SaleItemAllocation a " +
            "WHERE a.batch IS NULL AND a.saleItem.sale.date BETWEEN :start AND :end " +
            "AND a.saleItem.sale.status = com.vince.pos.shared.DocumentStatus.POSTED " +
            "AND a.saleItem.sale.customer IS NOT NULL " +
            "GROUP BY a.saleItem.sale.customer.id")
    List<Object[]> getPendingUnitsByCustomer(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    List<SaleItemAllocation> findByBatchId(Long batchId);
}