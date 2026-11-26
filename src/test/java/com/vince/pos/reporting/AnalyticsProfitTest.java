package com.vince.pos.reporting;

import com.vince.pos.sales.SaleItemAllocationRepository;
import com.vince.pos.sales.SaleItemRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class AnalyticsProfitTest {

    @Mock SaleItemRepository saleItemRepository;
    @Mock SaleItemAllocationRepository saleItemAllocationRepository;
    @InjectMocks AnalyticsController controller;

    private final LocalDateTime start = LocalDateTime.now().minusDays(7);
    private final LocalDateTime end = LocalDateTime.now();

    private List<Object[]> profitRows(Long id) {
        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[]{"Panadol 500mg", 12L, new BigDecimal("48.00"), new BigDecimal("14.00"), id});
        return rows;
    }

    private List<Object[]> pendingRows(Long id, long units) {
        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[]{id, units});
        return rows;
    }

    @Test
    void theSummaryWarnsWhenSomeUnitsHaveNoCostYet() {
        when(saleItemRepository.getProfitByProduct(start, end)).thenReturn(profitRows(1L));
        when(saleItemAllocationRepository.getPendingUnitsByProduct(start, end)).thenReturn(pendingRows(1L, 5));

        Map<String, Object> summary = controller.getSummary(start, end);

        assertThat(summary.get("costPendingUnits")).isEqualTo(5L);
        assertThat(summary.get("profitIsIncomplete")).isEqualTo(true);
    }

    @Test
    void theSummaryIsCleanWhenEveryUnitHasACost() {
        when(saleItemRepository.getProfitByProduct(start, end)).thenReturn(profitRows(1L));
        when(saleItemAllocationRepository.getPendingUnitsByProduct(start, end)).thenReturn(new ArrayList<>());

        Map<String, Object> summary = controller.getSummary(start, end);

        assertThat(summary.get("costPendingUnits")).isEqualTo(0L);
        assertThat(summary.get("profitIsIncomplete")).isEqualTo(false);
    }

    @Test
    void eachCategoryRowSaysHowManyOfItsUnitsAreStillWaitingForACost() {
        when(saleItemRepository.getProfitByCategory(start, end)).thenReturn(profitRows(7L));
        when(saleItemAllocationRepository.getPendingUnitsByCategory(start, end)).thenReturn(pendingRows(7L, 5));

        List<Map<String, Object>> result = controller.getProfitByCategory(start, end);

        assertThat(result.get(0).get("costPendingUnits")).isEqualTo(5L);
    }
}
