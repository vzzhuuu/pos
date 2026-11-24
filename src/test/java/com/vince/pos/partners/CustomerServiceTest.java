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

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock private CustomerRepository customerRepository;
    @Mock private AuditService auditService;
    @InjectMocks private CustomerService service;

    private CustomerRequestDTO request(String name) {
        CustomerRequestDTO dto = new CustomerRequestDTO();
        dto.setName(name);
        return dto;
    }

    private void givenSavingAssignsAnId() {
        when(customerRepository.save(any(Customer.class))).thenAnswer(i -> {
            Customer customer = i.getArgument(0);
            if (customer.getId() == null) customer.setId(5L);
            return customer;
        });
    }

    private Customer givenAnExistingCustomer() {
        Customer customer = new Customer();
        customer.setId(4L);
        customer.setName("Corner Cafe");
        customer.setPhone("03 5550 1234");
        customer.setAddress("12 High St");
        customer.setDiscountPercentage(new BigDecimal("5.00"));
        customer.setTaxFileNumber("111 222 333");
        when(customerRepository.findById(4L)).thenReturn(Optional.of(customer));
        return customer;
    }

    @Test
    void aNewCustomerWithNoDiscountSentStartsAtZero() {
        givenSavingAssignsAnId();

        Customer saved = service.create(request("Corner Cafe"));

        assertThat(saved.getDiscountPercentage()).isEqualByComparingTo("0");
    }

    @Test
    void creatingACustomerIsAudited() {
        givenSavingAssignsAnId();

        service.create(request("Corner Cafe"));

        verify(auditService).record(eq(AuditAction.CUSTOMER_CREATED), eq("Customer"), eq(5L),
                isNull(), eq("Corner Cafe"));
    }

    @Test
    void aBlankNameIsRefused() {
        assertThatThrownBy(() -> service.create(request("  ")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("name cannot be empty");
        verifyNoInteractions(customerRepository, auditService);
    }

    @Test
    void aNegativeDiscountIsRefused() {
        CustomerRequestDTO dto = request("Corner Cafe");
        dto.setDiscountPercentage(new BigDecimal("-1"));

        assertThatThrownBy(() -> service.create(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("cannot be negative");
    }

    @Test
    void aDiscountOverOneHundredIsRefused() {
        CustomerRequestDTO dto = request("Corner Cafe");
        dto.setDiscountPercentage(new BigDecimal("100.5"));

        assertThatThrownBy(() -> service.create(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("cannot exceed 100");
    }

    @Test
    void anUpdateKeepsTheTaxFileNumberWhenTheBrowserSendsNone() {
        givenAnExistingCustomer();
        givenSavingAssignsAnId();
        CustomerRequestDTO dto = request("Corner Cafe");
        dto.setPhone("03 5550 9999");

        Customer saved = service.update(4L, dto);

        assertThat(saved.getPhone()).isEqualTo("03 5550 9999");
        assertThat(saved.getTaxFileNumber()).isEqualTo("111 222 333");
    }

    @Test
    void anUpdateAuditsADiscountChangeWithBeforeAndAfter() {
        givenAnExistingCustomer();
        givenSavingAssignsAnId();
        CustomerRequestDTO dto = request("Corner Cafe");
        dto.setDiscountPercentage(new BigDecimal("10.00"));

        service.update(4L, dto);

        verify(auditService).record(eq(AuditAction.CUSTOMER_UPDATED), eq("Customer"), eq(4L), isNull(),
                eq("Corner Cafe: discountPercentage: 5.00 -> 10.00"));
    }

    @Test
    void aTaxFileNumberChangeIsAuditedWithoutShowingTheNumber() {
        givenAnExistingCustomer();
        givenSavingAssignsAnId();
        CustomerRequestDTO dto = request("Corner Cafe");
        dto.setTaxFileNumber("999 888 777");

        service.update(4L, dto);

        verify(auditService).record(eq(AuditAction.CUSTOMER_UPDATED), eq("Customer"), eq(4L), isNull(),
                eq("Corner Cafe: taxFileNumber: changed"));
    }

    @Test
    void anUpdateWithNothingChangedSavesAndAuditsNothing() {
        givenAnExistingCustomer();
        CustomerRequestDTO dto = request("Corner Cafe");
        dto.setDiscountPercentage(new BigDecimal("5"));   // same value as 5.00

        service.update(4L, dto);

        verify(customerRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void deletingACustomerIsAudited() {
        Customer existing = givenAnExistingCustomer();

        service.delete(4L);

        verify(customerRepository).delete(existing);
        verify(auditService).record(eq(AuditAction.CUSTOMER_DELETED), eq("Customer"), eq(4L),
                isNull(), eq("Corner Cafe"));
    }

    @Test
    void deletingACustomerWithSalesGivesAFriendlyMessage() {
        givenAnExistingCustomer();
        doThrow(new DataIntegrityViolationException("fk")).when(customerRepository).flush();

        assertThatThrownBy(() -> service.delete(4L))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("cannot be deleted");
        verifyNoInteractions(auditService);
    }
}