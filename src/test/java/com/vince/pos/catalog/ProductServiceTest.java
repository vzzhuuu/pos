package com.vince.pos.catalog;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock private ProductRepository productRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private AuditService auditService;
    @InjectMocks private ProductService service;

    private ProductRequestDTO request(String name, String retail, String wholesale) {
        ProductRequestDTO dto = new ProductRequestDTO();
        dto.setName(name);
        dto.setPriceRetail(retail == null ? null : new BigDecimal(retail));
        dto.setPriceWholesale(wholesale == null ? null : new BigDecimal(wholesale));
        return dto;
    }

    private ProductRequestDTO.CategoryRef categoryRef(Long id) {
        ProductRequestDTO.CategoryRef ref = new ProductRequestDTO.CategoryRef();
        ref.setId(id);
        return ref;
    }

    // The database gives a new product id 7 the first time it is saved
    private void givenSavingAssignsAnId() {
        when(productRepository.save(any(Product.class))).thenAnswer(i -> {
            Product product = i.getArgument(0);
            if (product.getId() == null) product.setId(7L);
            return product;
        });
    }

    private Category givenACategory(Long id, String prefix) {
        Category category = new Category();
        category.setId(id);
        category.setPrefix(prefix);
        return category;
    }

    private Product givenAnExistingProduct() {
        Product product = new Product();
        product.setId(3L);
        product.setCategory(givenACategory(2L, "pan"));
        product.setName("Panadol");
        product.setUnit("box");
        product.setPriceRetail(new BigDecimal("5.00"));
        product.setPriceWholesale(new BigDecimal("4.00"));
        product.setStock(40);
        product.setLowStockThreshold(10);
        product.setAvailable(true);
        product.setLeadTime(2);
        when(productRepository.findById(3L)).thenReturn(Optional.of(product));
        return product;
    }

    @Test
    void aNewProductGetsItsCodeFromTheCategoryPrefix() {
        Category category = givenACategory(2L, "pan");
        when(categoryRepository.findById(2L)).thenReturn(Optional.of(category));
        givenSavingAssignsAnId();
        ProductRequestDTO dto = request("Panadol", "5.00", "4.00");
        dto.setCategory(categoryRef(2L));

        Product saved = service.create(dto);

        assertThat(saved.getCode()).isEqualTo("PAN0007");
        assertThat(saved.getCategory()).isSameAs(category);
    }

    @Test
    void aNewProductWithOnlyTheRequiredFieldsGetsSafeDefaults() {
        givenSavingAssignsAnId();

        Product saved = service.create(request("Panadol", "5.00", "4.00"));

        assertThat(saved.getCode()).isEqualTo("PRD0007");
        assertThat(saved.getStock()).isZero();
        assertThat(saved.isAvailable()).isTrue();
        assertThat(saved.getLeadTime()).isZero();
        assertThat(saved.getLowStockThreshold()).isZero();
    }

    @Test
    void creatingAProductIsAudited() {
        givenSavingAssignsAnId();

        service.create(request("Panadol", "5.00", "4.00"));

        verify(auditService).record(eq(AuditAction.PRODUCT_CREATED), eq("Product"), eq(7L),
                isNull(), contains("Panadol"));
    }

    @Test
    void anUnknownCategoryIsRefusedAndNothingIsSaved() {
        when(categoryRepository.findById(9L)).thenReturn(Optional.empty());
        ProductRequestDTO dto = request("Panadol", "5.00", "4.00");
        dto.setCategory(categoryRef(9L));

        assertThatThrownBy(() -> service.create(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Unknown category");

        verify(productRepository, never()).save(any());
    }

    @Test
    void aMissingPriceIsRefusedWithAClearMessage() {
        assertThatThrownBy(() -> service.create(request("Panadol", "5.00", null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Wholesale price is required");
    }

    @Test
    void aNegativePriceIsRefused() {
        assertThatThrownBy(() -> service.create(request("Panadol", "-1.00", "4.00")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Retail price cannot be negative");
    }

    @Test
    void aBlankNameIsRefused() {
        assertThatThrownBy(() -> service.create(request("  ", "5.00", "4.00")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("name cannot be empty");
        verifyNoInteractions(productRepository, auditService);
    }

    @Test
    void anUpdateNeverTouchesStockOrFieldsTheBrowserDidNotSend() {
        Product existing = givenAnExistingProduct();
        givenSavingAssignsAnId();

        Product saved = service.update(3L, request("Panadol", "5.50", "4.00"));

        assertThat(saved.getPriceRetail()).isEqualByComparingTo("5.50");
        assertThat(saved.getStock()).isEqualTo(40);
        assertThat(saved.getLeadTime()).isEqualTo(2);
        assertThat(saved.getUnit()).isEqualTo("box");
        assertThat(saved.getLowStockThreshold()).isEqualTo(10);
        assertThat(saved.getCategory()).isSameAs(existing.getCategory());
    }

    @Test
    void anUpdateAuditsAPriceChangeWithBeforeAndAfter() {
        givenAnExistingProduct();
        givenSavingAssignsAnId();

        service.update(3L, request("Panadol", "6.00", "4.00"));

        ArgumentCaptor<String> details = ArgumentCaptor.forClass(String.class);
        verify(auditService).record(eq(AuditAction.PRODUCT_UPDATED), eq("Product"), eq(3L),
                isNull(), details.capture());
        assertThat(details.getValue()).isEqualTo("Panadol: priceRetail: 5.00 -> 6.00");
    }

    @Test
    void anUpdateWithNothingChangedSavesAndAuditsNothing() {
        givenAnExistingProduct();

        service.update(3L, request("Panadol", "5.0", "4"));   // same prices, different scale

        verify(productRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void deletingAProductIsAudited() {
        Product existing = givenAnExistingProduct();

        service.delete(3L);

        verify(productRepository).delete(existing);
        verify(auditService).record(eq(AuditAction.PRODUCT_DELETED), eq("Product"), eq(3L), isNull(), eq("Panadol"));
    }

    @Test
    void deletingAProductWithHistoryGivesAFriendlyMessage() {
        givenAnExistingProduct();
        doThrow(new DataIntegrityViolationException("fk")).when(productRepository).flush();

        assertThatThrownBy(() -> service.delete(3L))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("cannot be deleted");
        verifyNoInteractions(auditService);
    }

    @Test
    void aNewProductKeepsItsHna() {
        givenSavingAssignsAnId();
        ProductRequestDTO dto = request("Amoxicillin 500", "4600", "4400");
        dto.setHnaPpn(new BigDecimal("4000"));

        Product saved = service.create(dto);

        assertThat(saved.getHnaPpn()).isEqualByComparingTo("4000");
    }

    @Test
    void aNegativeHnaIsRefused() {
        ProductRequestDTO dto = request("Amoxicillin 500", "4600", "4400");
        dto.setHnaPpn(new BigDecimal("-1"));

        assertThatThrownBy(() -> service.create(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("HNA");
    }

    @Test
    void anUpdateCanSetTheHnaAndAuditsIt() {
        givenAnExistingProduct();
        givenSavingAssignsAnId();
        ProductRequestDTO dto = request("Panadol", "5.00", "4.00");
        dto.setHnaPpn(new BigDecimal("4000"));

        Product saved = service.update(3L, dto);

        assertThat(saved.getHnaPpn()).isEqualByComparingTo("4000");
        verify(auditService).record(eq(AuditAction.PRODUCT_UPDATED), eq("Product"), eq(3L),
                isNull(), contains("hnaPpn"));
    }

    @Test
    void anUpdateThatDoesNotSendTheHnaLeavesItAlone() {
        Product existing = givenAnExistingProduct();
        existing.setHnaPpn(new BigDecimal("4000"));

        Product result = service.update(3L, request("Panadol", "5.00", "4.00"));

        assertThat(result.getHnaPpn()).isEqualByComparingTo("4000");
    }
}