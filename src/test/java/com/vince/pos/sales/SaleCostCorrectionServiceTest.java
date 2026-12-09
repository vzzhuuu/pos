package com.vince.pos.sales;

import com.vince.pos.inventory.ProductBatch;
import com.vince.pos.salesrules.SaleCostCorrectionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SaleCostCorrectionServiceTest {

    @Mock SaleItemAllocationRepository saleItemAllocationRepository;
    @Mock SaleItemRepository saleItemRepository;
    @InjectMocks
    SaleCostCorrectionService service;

    private ProductBatch batch;

    @BeforeEach
    void setUp() {
        batch = new ProductBatch();
        batch.setId(7L);
    }

    private SaleItem line(long id, String cost) {
        SaleItem item = new SaleItem();
        item.setId(id);
        item.setCost(new BigDecimal(cost));
        return item;
    }

    private SaleItemAllocation allocation(SaleItem item, int quantity, String unitCost) {
        return new SaleItemAllocation(null, item, batch, quantity, new BigDecimal(unitCost));
    }

    @Test
    void aDearerCostRaisesTheAllocationAndTheSaleLineCost() {
        SaleItem item = line(1L, "10.00");
        SaleItemAllocation allocation = allocation(item, 5, "2.00");
        when(saleItemAllocationRepository.findByBatchId(7L)).thenReturn(List.of(allocation));

        int units = service.applyCostChange(batch, new BigDecimal("0.50"));

        assertThat(units).isEqualTo(5);
        assertThat(allocation.getUnitCost()).isEqualByComparingTo("2.50");
        assertThat(item.getCost()).isEqualByComparingTo("12.50");   // 10.00 + 5 x 0.50
        verify(saleItemAllocationRepository).save(allocation);
        verify(saleItemRepository).save(item);
    }

    @Test
    void aCheaperCostLowersThem() {
        SaleItem item = line(1L, "10.00");
        SaleItemAllocation allocation = allocation(item, 5, "2.00");
        when(saleItemAllocationRepository.findByBatchId(7L)).thenReturn(List.of(allocation));

        service.applyCostChange(batch, new BigDecimal("-0.25"));

        assertThat(allocation.getUnitCost()).isEqualByComparingTo("1.75");
        assertThat(item.getCost()).isEqualByComparingTo("8.75");
    }

    @Test
    void everySaleLineUsingTheBatchIsRestated() {
        SaleItem first = line(1L, "10.00");
        SaleItem second = line(2L, "6.00");
        when(saleItemAllocationRepository.findByBatchId(7L))
                .thenReturn(List.of(allocation(first, 5, "2.00"), allocation(second, 3, "2.00")));

        int units = service.applyCostChange(batch, new BigDecimal("0.50"));

        assertThat(units).isEqualTo(8);
        assertThat(first.getCost()).isEqualByComparingTo("12.50");
        assertThat(second.getCost()).isEqualByComparingTo("7.50");
    }

    @Test
    void aBatchWithNoSalesChangesNothing() {
        when(saleItemAllocationRepository.findByBatchId(7L)).thenReturn(List.of());

        int units = service.applyCostChange(batch, new BigDecimal("0.50"));

        assertThat(units).isEqualTo(0);
        verifyNoInteractions(saleItemRepository);
    }
}