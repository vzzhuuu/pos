package com.vince.pos.pharmacy;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PharmacyProductServiceTest {

    @Mock private PharmacyProductInfoRepository infoRepository;
    @Mock private ProductRepository productRepository;
    @Mock private AuditService auditService;
    @InjectMocks private PharmacyProductService service;

    private void givenProduct5() {
        Product product = new Product();
        product.setId(5L);
        product.setName("Panadol");
        when(productRepository.findById(5L)).thenReturn(Optional.of(product));
    }

    private PharmacyProductInfo givenARowWith(ProductType type) {
        PharmacyProductInfo row = new PharmacyProductInfo(5L, type);
        when(infoRepository.findById(5L)).thenReturn(Optional.of(row));
        return row;
    }

    @Test
    void aProductWithNoRowHasNoType() {
        givenProduct5();
        when(infoRepository.findById(5L)).thenReturn(Optional.empty());

        assertThat(service.get(5L).productType()).isNull();
    }

    @Test
    void settingATypeSavesItAndAudits() {
        givenProduct5();
        when(infoRepository.findById(5L)).thenReturn(Optional.empty());

        PharmacyProductDTO result = service.set(5L, new PharmacyProductDTO(ProductType.OTC));

        ArgumentCaptor<PharmacyProductInfo> saved = ArgumentCaptor.forClass(PharmacyProductInfo.class);
        verify(infoRepository).save(saved.capture());
        assertThat(saved.getValue().getProductId()).isEqualTo(5L);
        assertThat(saved.getValue().getProductType()).isEqualTo(ProductType.OTC);
        assertThat(result.productType()).isEqualTo(ProductType.OTC);
        verify(auditService).record(eq(AuditAction.PRODUCT_UPDATED), eq("Product"), eq(5L),
                isNull(), contains("productType"));
    }

    @Test
    void changingTheTypeUpdatesTheSameRow() {
        givenProduct5();
        PharmacyProductInfo row = givenARowWith(ProductType.ETC);

        service.set(5L, new PharmacyProductDTO(ProductType.OTC));

        assertThat(row.getProductType()).isEqualTo(ProductType.OTC);
        verify(infoRepository).save(row);
    }

    @Test
    void sendingTheSameTypeAgainSavesAndAuditsNothing() {
        givenProduct5();
        givenARowWith(ProductType.OTC);

        service.set(5L, new PharmacyProductDTO(ProductType.OTC));

        verify(infoRepository, never()).save(any());
        verify(infoRepository, never()).delete(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void sendingNoTypeClearsTheRow() {
        givenProduct5();
        PharmacyProductInfo row = givenARowWith(ProductType.ETC);

        PharmacyProductDTO result = service.set(5L, new PharmacyProductDTO(null));

        verify(infoRepository).delete(row);
        assertThat(result.productType()).isNull();
    }

    @Test
    void anUnknownProductIsRefused() {
        when(productRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.set(9L, new PharmacyProductDTO(ProductType.OTC)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Unknown product");

        verify(infoRepository, never()).save(any());
    }
}