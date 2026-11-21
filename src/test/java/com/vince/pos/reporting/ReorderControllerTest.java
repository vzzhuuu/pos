package com.vince.pos.reporting;

import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.sales.SaleItemRepository;
import com.vince.pos.settings.SettingsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReorderControllerTest {

    @Mock private ProductRepository productRepository;
    @Mock private SaleItemRepository saleItemRepository;
    @Mock private SettingsRepository settingsRepository;

    @InjectMocks private ReorderController controller;

    private Product product;

    @BeforeEach
    void setUp() {
        product = new Product();
        product.setId(1L);
        product.setName("Coca Cola 1.25L");
        product.setLeadTime(3);                       // + 2 buffer days = 5
        when(productRepository.findAll()).thenReturn(List.of(product));
        when(settingsRepository.findAll()).thenReturn(List.of());   // default buffer = 2
    }

    // The controller asks for the 3-month sales first, then the 2-week sales.
    private void sales(long threeMonths, long twoWeeks) {
        when(saleItemRepository.getQuantitySoldByProduct(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.<Object[]>of(new Object[]{1L, threeMonths}))
                .thenReturn(List.<Object[]>of(new Object[]{1L, twoWeeks}));
    }

    @Test
    void alertsWhenRecentSalesWillRunStockOutInsideTheLeadTime() {
        product.setStock(10);
        sales(90, 28);                                // 2 per day recently -> 5 days left

        List<Map<String, Object>> alerts = controller.getReorderAlerts();

        assertThat(alerts).hasSize(1);
        assertThat(alerts.get(0).get("daysUntilStockout")).isEqualTo(5L);
        assertThat(alerts.get(0).get("suggestedReorderQty")).isEqualTo(30L);   // 90 / 3 months
    }

    @Test
    void noAlertWhenRecentSalesAreSlowEvenIfThreeMonthsWasBusy() {
        product.setStock(30);
        sales(90, 14);                                // 1 per day recently -> 30 days left

        assertThat(controller.getReorderAlerts()).isEmpty();
    }
}