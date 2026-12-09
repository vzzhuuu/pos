package com.vince.pos.salesrules;

import com.vince.pos.inventory.ProductBatch;
import com.vince.pos.sales.SaleItem;
import com.vince.pos.sales.SaleItemAllocation;
import com.vince.pos.sales.SaleItemAllocationRepository;
import com.vince.pos.sales.SaleItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

// When a batch's cost is corrected, every unit still sold from it is restated by the same
// amount per unit, so sale line costs and profit reports follow. Returned or reversed units
// have no allocation left, so they are not touched.
@Service
@RequiredArgsConstructor
public class SaleCostCorrectionService {

    private final SaleItemAllocationRepository saleItemAllocationRepository;
    private final SaleItemRepository saleItemRepository;

    // Returns how many sold units were restated
    @Transactional
    public int applyCostChange(ProductBatch batch, BigDecimal costChangePerUnit) {
        int units = 0;
        for (SaleItemAllocation allocation : saleItemAllocationRepository.findByBatchId(batch.getId())) {
            SaleItem line = allocation.getSaleItem();
            allocation.setUnitCost(allocation.getUnitCost().add(costChangePerUnit));
            line.setCost(line.getCost().add(costChangePerUnit.multiply(BigDecimal.valueOf(allocation.getQuantity()))));
            saleItemAllocationRepository.save(allocation);
            saleItemRepository.save(line);
            units += allocation.getQuantity();
        }
        return units;
    }
}