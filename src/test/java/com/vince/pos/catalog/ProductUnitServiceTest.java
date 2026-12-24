package com.vince.pos.catalog;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductUnitServiceTest {

    @Mock private ProductUnitRepository productUnitRepository;
    @Mock private ProductRepository productRepository;
    @Mock private AuditService auditService;
    @InjectMocks private ProductUnitService service;

    private ProductUnitRequestDTO request(String name, Integer factor, String price, Long productId) {
        ProductUnitRequestDTO dto = new ProductUnitRequestDTO();
        dto.setUnitName(name);
        dto.setConversionFactor(factor);
        dto.setOverridePrice(price == null ? null : new BigDecimal(price));
        if (productId != null) {
            ProductUnitRequestDTO.ProductRef ref = new ProductUnitRequestDTO.ProductRef();
            ref.setId(productId);
            dto.setProduct(ref);
        }
        return dto;
    }

    private Product givenAProduct() {
        Product product = new Product();
        product.setId(5L);
        product.setName("Panadol");
        return product;
    }

    private void givenSavingAssignsAnId() {
        when(productUnitRepository.save(any(ProductUnit.class))).thenAnswer(i -> {
            ProductUnit unit = i.getArgument(0);
            if (unit.getId() == null) unit.setId(9L);
            return unit;
        });
    }

    private ProductUnit givenAnExistingUnit() {
        ProductUnit unit = new ProductUnit();
        unit.setId(3L);
        unit.setProduct(givenAProduct());
        unit.setUnitName("carton");
        unit.setConversionFactor(12);
        unit.setOverridePrice(new BigDecimal("3.50"));
        when(productUnitRepository.findById(3L)).thenReturn(Optional.of(unit));
        return unit;
    }

    @Test
    void creatingAUnitIsAudited() {
        when(productRepository.findById(5L)).thenReturn(Optional.of(givenAProduct()));
        givenSavingAssignsAnId();

        service.create(request("carton", 12, null, 5L));

        verify(auditService).record(eq(AuditAction.PRODUCT_UNIT_CREATED), eq("ProductUnit"), eq(9L),
                isNull(), eq("Panadol / carton, factor 12"));
    }

    @Test
    void aUnitNeedsAFactorAboveZero() {
        assertThatThrownBy(() -> service.create(request("carton", 0, null, 5L)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("greater than 0");
    }

    @Test
    void aMissingFactorIsRefusedWhenCreating() {
        assertThatThrownBy(() -> service.create(request("carton", null, null, 5L)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Conversion factor is required");
    }

    @Test
    void aNegativeOverridePriceIsRefused() {
        assertThatThrownBy(() -> service.create(request("carton", 12, "-1", 5L)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("cannot be negative");
    }

    @Test
    void aBlankUnitNameIsRefused() {
        assertThatThrownBy(() -> service.create(request("  ", 12, null, 5L)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("name cannot be empty");
        verifyNoInteractions(productUnitRepository, auditService);
    }

    @Test
    void anUnknownProductIsRefused() {
        when(productRepository.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(request("carton", 12, null, 5L)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Unknown product");
        verify(productUnitRepository, never()).save(any());
    }

    @Test
    void theFactorCanBeChangedAndTheChangeIsAudited() {
        givenAnExistingUnit();
        givenSavingAssignsAnId();

        ProductUnit saved = service.update(3L, request("carton", 24, "3.50", 5L));

        assertThat(saved.getConversionFactor()).isEqualTo(24);
        verify(auditService).record(eq(AuditAction.PRODUCT_UNIT_UPDATED), eq("ProductUnit"), eq(3L), isNull(),
                eq("Panadol / carton: conversionFactor: 12 -> 24"));
    }

    @Test
    void aUnitCannotBeMovedToAnotherProduct() {
        givenAnExistingUnit();

        assertThatThrownBy(() -> service.update(3L, request("carton", 12, "3.50", 99L)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("another product");
        verify(productUnitRepository, never()).save(any());
    }

    @Test
    void sendingNoOverridePriceClearsTheOverrideAndIsAudited() {
        givenAnExistingUnit();
        givenSavingAssignsAnId();

        ProductUnit saved = service.update(3L, request("carton", 12, null, 5L));

        assertThat(saved.getOverridePrice()).isNull();
        verify(auditService).record(eq(AuditAction.PRODUCT_UNIT_UPDATED), eq("ProductUnit"), eq(3L), isNull(),
                eq("Panadol / carton: overridePrice: 3.50 -> (none)"));
    }

    @Test
    void anUpdateWithNothingChangedSavesAndAuditsNothing() {
        givenAnExistingUnit();

        service.update(3L, request("carton", 12, "3.5", 5L));   // same price, different scale

        verify(productUnitRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void deletingAUnitIsAudited() {
        ProductUnit existing = givenAnExistingUnit();

        service.delete(3L);

        verify(productUnitRepository).delete(existing);
        verify(auditService).record(eq(AuditAction.PRODUCT_UNIT_DELETED), eq("ProductUnit"), eq(3L),
                isNull(), eq("Panadol / carton"));
    }

    @Test
    void deletingAUsedUnitGivesAFriendlyMessage() {
        givenAnExistingUnit();
        doThrow(new DataIntegrityViolationException("fk")).when(productUnitRepository).flush();

        assertThatThrownBy(() -> service.delete(3L))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("cannot be deleted");
        verifyNoInteractions(auditService);
    }

    @Test
    void aSecondUnitWithTheSameNameIsRefusedWhateverItsCase() {
        when(productRepository.findById(5L)).thenReturn(Optional.of(givenAProduct()));
        ProductUnit carton = new ProductUnit();
        carton.setId(3L);
        carton.setUnitName("carton");
        when(productUnitRepository.findByProductIdAndUnitNameIgnoreCase(5L, "Carton"))
                .thenReturn(List.of(carton));

        assertThatThrownBy(() -> service.create(request("Carton", 12, null, 5L)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("already has a unit");

        verify(productUnitRepository, never()).save(any());
    }

    @Test
    void renamingAUnitToAnotherUnitsNameIsRefused() {
        givenAnExistingUnit();   // unit 3, "carton", product 5
        ProductUnit box = new ProductUnit();
        box.setId(4L);
        box.setUnitName("box");
        when(productUnitRepository.findByProductIdAndUnitNameIgnoreCase(5L, "box"))
                .thenReturn(List.of(box));

        assertThatThrownBy(() -> service.update(3L, request("box", 12, "3.50", null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("already has a unit");

        verify(productUnitRepository, never()).save(any());
    }

    @Test
    void aUnitMayChangeTheCaseOfItsOwnName() {
        ProductUnit existing = givenAnExistingUnit();
        givenSavingAssignsAnId();
        when(productUnitRepository.findByProductIdAndUnitNameIgnoreCase(5L, "Carton"))
                .thenReturn(List.of(existing));

        ProductUnit saved = service.update(3L, request("Carton", 12, "3.50", null));

        assertThat(saved.getUnitName()).isEqualTo("Carton");
    }

    @Test
    void anOldDuplicateCanStillHaveItsFactorChanged() {
        givenAnExistingUnit();
        givenSavingAssignsAnId();

        ProductUnit saved = service.update(3L, request("carton", 24, "3.50", null));

        assertThat(saved.getConversionFactor()).isEqualTo(24);
        verify(productUnitRepository, never()).findByProductIdAndUnitNameIgnoreCase(any(), any());
    }

    @Test
    void aNewUnitWithAFreeNameIsSaved() {
        when(productRepository.findById(5L)).thenReturn(Optional.of(givenAProduct()));
        givenSavingAssignsAnId();

        ProductUnit saved = service.create(request("  strip ", 10, null, 5L));

        assertThat(saved.getUnitName()).isEqualTo("strip");
    }

    @Test
    void aUnitNamedLikeTheBaseUnitIsRefused() {
        Product product = givenAProduct();
        product.setUnit("tablet");
        when(productRepository.findById(5L)).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> service.create(request("Tablet", 1, null, 5L)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("base unit");

        verify(productUnitRepository, never()).save(any());
    }

    @Test
    void renamingAUnitToTheBaseUnitNameIsRefused() {
        ProductUnit existing = givenAnExistingUnit();
        existing.getProduct().setUnit("tablet");

        assertThatThrownBy(() -> service.update(3L, request("Tablet", 12, "3.50", null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("base unit");

        verify(productUnitRepository, never()).save(any());
    }
}