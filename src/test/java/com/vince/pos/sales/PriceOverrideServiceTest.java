package com.vince.pos.sales;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.*;
import com.vince.pos.identity.ApprovalDTO;
import com.vince.pos.identity.ApprovalService;
import com.vince.pos.identity.Permission;
import com.vince.pos.partners.Customer;
import com.vince.pos.partners.CustomerRepository;
import com.vince.pos.partners.CustomerType;
import com.vince.pos.salesrules.PriceOverrideService;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
// plus imports for Product, ProductUnit, Customer, CustomerType, the repositories and ProductUnitService

@ExtendWith(MockitoExtension.class)
class PriceOverrideServiceTest {

    @Mock ProductRepository productRepository;
    @Mock ProductUnitRepository productUnitRepository;
    @Mock CustomerRepository customerRepository;
    @Mock ProductUnitService productUnitService;
    @Mock ApprovalService approvalService;
    @Mock AuditService auditService;
    @InjectMocks
    PriceOverrideService service;

    private Product panadol() {
        Product p = new Product();
        p.setId(1L);
        p.setName("Panadol 500mg");
        p.setPriceRetail(new BigDecimal("4.50"));
        p.setPriceWholesale(new BigDecimal("3.60"));
        return p;
    }

    private SaleItem line(Product p, String price, String discount) {
        SaleItem item = new SaleItem();
        item.setProduct(p);
        item.setUnitPrice(new BigDecimal(price));
        item.setDiscount(new BigDecimal(discount));
        return item;
    }

    @Test
    void sellingAtTheListPriceNeedsNoApproval() {
        Product p = panadol();
        when(productRepository.findById(1L)).thenReturn(Optional.of(p));

        List<String> result = service.authorise(new Sale(), List.of(line(p, "4.50", "0")),
                BigDecimal.ZERO, null);

        assertThat(result).isEmpty();
        verifyNoInteractions(approvalService);
    }

    @Test
    void aWholesaleCustomerIsSoldAtTheWholesalePrice() {
        Product p = panadol();
        Customer c = new Customer();
        c.setId(7L);
        c.setPriceTier(CustomerType.WHOLESALE);
        Sale sale = new Sale();
        sale.setCustomer(c);
        when(customerRepository.findById(7L)).thenReturn(Optional.of(c));
        when(productRepository.findById(1L)).thenReturn(Optional.of(p));

        List<String> result = service.authorise(sale, List.of(line(p, "3.60", "0")),
                BigDecimal.ZERO, null);

        assertThat(result).isEmpty();
        verifyNoInteractions(approvalService);
    }

    @Test
    void aChangedUnitPriceNeedsApproval() {
        Product p = panadol();
        ApprovalDTO approval = new ApprovalDTO();
        when(productRepository.findById(1L)).thenReturn(Optional.of(p));

        List<String> result = service.authorise(new Sale(), List.of(line(p, "4.00", "0")),
                BigDecimal.ZERO, approval);

        assertThat(result).hasSize(1);
        assertThat(result.get(0)).contains("list price 4.50").contains("charged 4.00");
        verify(approvalService).authorise(Permission.PRICE_OVERRIDE, approval);
    }

    @Test
    void aLineDiscountNeedsApproval() {
        Product p = panadol();
        when(productRepository.findById(1L)).thenReturn(Optional.of(p));

        List<String> result = service.authorise(new Sale(), List.of(line(p, "4.50", "1.00")),
                BigDecimal.ZERO, null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0)).contains("line discount 1.00");
        verify(approvalService).authorise(eq(Permission.PRICE_OVERRIDE), any());
    }

    @Test
    void anOverallDiscountNeedsApproval() {
        Product p = panadol();
        when(productRepository.findById(1L)).thenReturn(Optional.of(p));

        List<String> result = service.authorise(new Sale(), List.of(line(p, "4.50", "0")),
                new BigDecimal("5"), null);

        assertThat(result).containsExactly("overall discount 5.00");
        verify(approvalService).authorise(eq(Permission.PRICE_OVERRIDE), any());
    }

    @Test
    void aUnitLineIsComparedWithTheUnitsOwnPrice() {
        Product p = panadol();
        ProductUnit carton = new ProductUnit();
        carton.setId(3L);
        carton.setProduct(p);
        SaleItem item = line(p, "54.00", "0");
        item.setProductUnit(carton);
        when(productRepository.findById(1L)).thenReturn(Optional.of(p));
        when(productUnitRepository.findById(3L)).thenReturn(Optional.of(carton));
        when(productUnitService.getEffectivePrice(carton, false)).thenReturn(new BigDecimal("54.00"));

        List<String> result = service.authorise(new Sale(), List.of(item), BigDecimal.ZERO, null);

        assertThat(result).isEmpty();
        verifyNoInteractions(approvalService);
    }

    @Test
    void aUnitFromAnotherProductIsRefused() {
        Product p = panadol();
        Product other = new Product();
        other.setId(2L);
        ProductUnit foreign = new ProductUnit();
        foreign.setId(9L);
        foreign.setProduct(other);
        SaleItem item = line(p, "4.50", "0");
        item.setProductUnit(foreign);
        when(productRepository.findById(1L)).thenReturn(Optional.of(p));
        when(productUnitRepository.findById(9L)).thenReturn(Optional.of(foreign));

        assertThatThrownBy(() -> service.authorise(new Sale(), List.of(item), BigDecimal.ZERO, null))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("does not belong");
    }

    @Test
    void aRefusedApprovalStopsTheSale() {
        Product p = panadol();
        when(productRepository.findById(1L)).thenReturn(Optional.of(p));
        doThrow(new AccessDeniedException("This action needs a manager's approval"))
                .when(approvalService).authorise(eq(Permission.PRICE_OVERRIDE), any());

        assertThatThrownBy(() -> service.authorise(new Sale(), List.of(line(p, "4.00", "0")),
                BigDecimal.ZERO, null))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void anOverrideIsWrittenToTheAuditLog() {
        service.record(5L, List.of("Panadol 500mg: list price 4.50, charged 4.00"));

        verify(auditService).record(eq(AuditAction.PRICE_OVERRIDE), eq("Sale"), eq(5L),
                isNull(), contains("list price 4.50"));
    }

    @Test
    void nothingIsAuditedWhenThereWasNoOverride() {
        service.record(5L, List.of());

        verifyNoInteractions(auditService);
    }
}