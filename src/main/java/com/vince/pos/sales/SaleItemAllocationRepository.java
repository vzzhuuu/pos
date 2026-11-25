package com.vince.pos.sales;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SaleItemAllocationRepository extends JpaRepository<SaleItemAllocation, Long> {
    List<SaleItemAllocation> findBySaleItemId(Long saleItemId);
    List<SaleItemAllocation> findBySaleItemIdOrderByIdDesc(Long saleItemId);
    List<SaleItemAllocation> findByBatchIsNullAndSaleItemProductIdOrderByIdAsc(Long productId);
    List<SaleItemAllocation> findByBatchIsNullOrderByIdAsc();
}