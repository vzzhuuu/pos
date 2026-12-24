package com.vince.pos.pricing;

import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.inventory.HppService;
import com.vince.pos.settings.CostingSettingsService;
import com.vince.pos.settings.HppMethod;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductCostingServiceTest {

    @Mock private ProductRepository productRepository;
    @Mock private HppService hppService;
    @Mock private CostingSettingsService costingSettingsService;
    @InjectMocks private ProductCostingService service;

    private void givenProduct5() {
        Product product = new Product();
        product.setId(5L);
        product.setPriceRetail(new BigDecimal("4600.00"));
        product.setHnaPpn(new BigDecimal("4000.00"));
        when(productRepository.findById(5L)).thenReturn(Optional.of(product));
    }

    @Test
    void theNumbersForTabTwoAreAllInOnePlace() {
        givenProduct5();
        when(costingSettingsService.hppMethod()).thenReturn(HppMethod.FIFO);
        when(hppService.hppLive(5L, HppMethod.FIFO)).thenReturn(new BigDecimal("3800.00"));

        ProductCostingDTO result = service.costing(5L);

        assertThat(result.hppMethod()).isEqualTo(HppMethod.FIFO);
        assertThat(result.hnaPpn()).isEqualByComparingTo("4000");
        assertThat(result.priceRetail()).isEqualByComparingTo("4600");
        assertThat(result.hppLive()).isEqualByComparingTo("3800");
        assertThat(result.retailMargin()).isEqualByComparingTo("17.39");   // the owner's example
    }

    @Test
    void theChosenCompanyMethodDecidesTheHpp() {
        givenProduct5();
        when(costingSettingsService.hppMethod()).thenReturn(HppMethod.AVERAGE);
        when(hppService.hppLive(5L, HppMethod.AVERAGE)).thenReturn(new BigDecimal("3920.00"));

        ProductCostingDTO result = service.costing(5L);

        assertThat(result.hppMethod()).isEqualTo(HppMethod.AVERAGE);
        assertThat(result.retailMargin()).isEqualByComparingTo("14.78");
        verify(hppService).hppLive(5L, HppMethod.AVERAGE);
    }

    @Test
    void aProductNeverBoughtHasNoCostAndNoMargin() {
        givenProduct5();
        when(costingSettingsService.hppMethod()).thenReturn(HppMethod.FIFO);
        when(hppService.hppLive(5L, HppMethod.FIFO)).thenReturn(null);

        ProductCostingDTO result = service.costing(5L);

        assertThat(result.hppLive()).isNull();
        assertThat(result.retailMargin()).isNull();
        assertThat(result.priceRetail()).isEqualByComparingTo("4600");
    }

    @Test
    void anUnknownProductIsRefused() {
        when(productRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.costing(9L))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Unknown product");

        verifyNoInteractions(hppService);
    }
}