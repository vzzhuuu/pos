package com.vince.pos.partners;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SupplierServiceTest {

    @Mock private SupplierRepository supplierRepository;
    @Mock private AuditService auditService;
    @InjectMocks private SupplierService service;

    private SupplierRequestDTO request(String name, String phone) {
        SupplierRequestDTO dto = new SupplierRequestDTO();
        dto.setName(name);
        dto.setPhone(phone);
        return dto;
    }

    private void givenSavingAssignsAnId() {
        when(supplierRepository.save(any(Supplier.class))).thenAnswer(i -> {
            Supplier supplier = i.getArgument(0);
            if (supplier.getId() == null) supplier.setId(6L);
            return supplier;
        });
    }

    private Supplier givenAnExistingSupplier() {
        Supplier supplier = new Supplier();
        supplier.setId(2L);
        supplier.setName("Fresh Wholesale");
        supplier.setPhone("03 5550 1111");
        supplier.setAddress("4 Dock Rd");
        when(supplierRepository.findById(2L)).thenReturn(Optional.of(supplier));
        return supplier;
    }

    @Test
    void creatingASupplierIsAudited() {
        givenSavingAssignsAnId();

        service.create(request("Fresh Wholesale", "03 5550 1111"));

        verify(auditService).record(eq(AuditAction.SUPPLIER_CREATED), eq("Supplier"), eq(6L),
                isNull(), eq("Fresh Wholesale"));
    }

    @Test
    void aBlankSupplierNameIsRefused() {
        assertThatThrownBy(() -> service.create(request("  ", "03 5550 1111")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("name cannot be empty");
        verifyNoInteractions(supplierRepository, auditService);
    }

    @Test
    void anUpdateAuditsAChangeWithBeforeAndAfter() {
        givenAnExistingSupplier();
        givenSavingAssignsAnId();

        service.update(2L, request("Fresh Wholesale", "03 5550 2222"));

        verify(auditService).record(eq(AuditAction.SUPPLIER_UPDATED), eq("Supplier"), eq(2L), isNull(),
                eq("Fresh Wholesale: phone: 03 5550 1111 -> 03 5550 2222"));
    }

    @Test
    void anUpdateKeepsThePhoneAndAddressTheBrowserDidNotSend() {
        givenAnExistingSupplier();
        givenSavingAssignsAnId();

        Supplier saved = service.update(2L, request("Fresh Wholesale Co", null));

        assertThat(saved.getName()).isEqualTo("Fresh Wholesale Co");
        assertThat(saved.getPhone()).isEqualTo("03 5550 1111");
        assertThat(saved.getAddress()).isEqualTo("4 Dock Rd");
    }

    @Test
    void deletingASupplierIsAudited() {
        Supplier existing = givenAnExistingSupplier();

        service.delete(2L);

        verify(supplierRepository).delete(existing);
        verify(auditService).record(eq(AuditAction.SUPPLIER_DELETED), eq("Supplier"), eq(2L),
                isNull(), eq("Fresh Wholesale"));
    }

    @Test
    void deletingASupplierWithPurchasesGivesAFriendlyMessage() {
        givenAnExistingSupplier();
        doThrow(new DataIntegrityViolationException("fk")).when(supplierRepository).flush();

        assertThatThrownBy(() -> service.delete(2L))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("cannot be deleted");
        verifyNoInteractions(auditService);
    }
}