package com.vince.pos.reporting;

import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.sales.SaleItemRepository;
import com.vince.pos.settings.CostingSettingsService;
import com.vince.pos.settings.RopMethod;
import com.vince.pos.settings.Settings;
import com.vince.pos.settings.SettingsRepository;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RopServiceTest {

    @Mock private ProductRepository productRepository;
    @Mock private SaleItemRepository saleItemRepository;
    @Mock private SettingsRepository settingsRepository;
    @Mock private CostingSettingsService costingSettingsService;
    @InjectMocks private RopService service;

    // Product 5: typed threshold 10, lead time 3 days
    private void givenProduct5() {
        Product product = new Product();
        product.setId(5L);
        product.setLowStockThreshold(10);
        product.setLeadTime(3);
        when(productRepository.findById(5L)).thenReturn(Optional.of(product));
    }

    private void givenSafetyDays(int days) {
        Settings settings = new Settings();
        settings.setReorderBufferDays(days);
        when(settingsRepository.findAll()).thenReturn(List.of(settings));
    }

    private void givenSold(Long units) {
        when(saleItemRepository.quantitySoldOfProduct(eq(5L), any(), any())).thenReturn(units);
    }

    @Test
    void withTheManualMethodTheTypedNumberIsTheRop() {
        givenProduct5();
        when(costingSettingsService.ropMethod()).thenReturn(RopMethod.MANUAL);

        RopDTO result = service.ropFor(5L);

        assertThat(result.method()).isEqualTo(RopMethod.MANUAL);
        assertThat(result.rop()).isEqualTo(10);
        verifyNoInteractions(saleItemRepository);
    }

    @Test
    void theMovingAverageIsDailySalesTimesLeadTimePlusSafetyDays() {
        givenProduct5();
        when(costingSettingsService.ropMethod()).thenReturn(RopMethod.MOVING_AVERAGE);
        givenSafetyDays(2);
        givenSold(28L);   // 2 a day over 14 days

        RopDTO result = service.ropFor(5L);

        assertThat(result.method()).isEqualTo(RopMethod.MOVING_AVERAGE);
        assertThat(result.rop()).isEqualTo(10);   // 2 a day x (3 + 2) days
    }

    @Test
    void aPartOfAUnitIsRoundedUp() {
        givenProduct5();
        when(costingSettingsService.ropMethod()).thenReturn(RopMethod.MOVING_AVERAGE);
        givenSafetyDays(2);
        givenSold(10L);   // 10 x 5 / 14 = 3.57

        assertThat(service.ropFor(5L).rop()).isEqualTo(4);
    }

    @Test
    void noSalesInTheWindowMeansARopOfZero() {
        givenProduct5();
        when(costingSettingsService.ropMethod()).thenReturn(RopMethod.MOVING_AVERAGE);
        givenSafetyDays(2);
        givenSold(null);

        assertThat(service.ropFor(5L).rop()).isZero();
    }

    @Test
    void theLastTwoWeeksOfSalesAreUsed() {
        givenProduct5();
        when(costingSettingsService.ropMethod()).thenReturn(RopMethod.MOVING_AVERAGE);
        givenSafetyDays(2);
        givenSold(0L);

        service.ropFor(5L);

        ArgumentCaptor<LocalDateTime> start = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> end = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(saleItemRepository).quantitySoldOfProduct(eq(5L), start.capture(), end.capture());
        assertThat(Duration.between(start.getValue(), end.getValue())).isEqualTo(Duration.ofDays(14));
    }

    @Test
    void withNoSettingsRowTwoSafetyDaysApply() {
        givenProduct5();
        when(costingSettingsService.ropMethod()).thenReturn(RopMethod.MOVING_AVERAGE);
        when(settingsRepository.findAll()).thenReturn(List.of());
        givenSold(14L);   // 1 a day

        assertThat(service.ropFor(5L).rop()).isEqualTo(5);   // 1 x (3 + 2)
    }

    @Test
    void anUnknownProductIsRefused() {
        when(productRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.ropFor(9L))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Unknown product");
    }
}