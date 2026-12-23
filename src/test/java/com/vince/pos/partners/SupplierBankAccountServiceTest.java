package com.vince.pos.partners;

import com.vince.pos.audit.AuditService;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SupplierBankAccountServiceTest {

    @Mock SupplierBankAccountRepository accounts;
    @Mock SupplierRepository suppliers;
    @Mock AuditService auditService;
    @InjectMocks SupplierBankAccountService service;

    private Supplier supplier;

    @BeforeEach
    void setUp() {
        supplier = new Supplier(3L, "Fresh Wholesale", "03 5550 1111", "4 Dock Rd");
    }

    private SupplierBankAccountRequestDTO request(String bank, String number, Boolean primary, Boolean active) {
        return new SupplierBankAccountRequestDTO(bank, number, " PT Fresh ", primary, active);
    }

    private SupplierBankAccount existing(long id, boolean primary) {
        SupplierBankAccount a = new SupplierBankAccount();
        a.setId(id);
        a.setSupplier(supplier);
        a.setBankName("BCA");
        a.setAccountNumber("111");
        a.setPrimary(primary);
        return a;
    }

    private void givenSaveReturnsItsArgument() {
        when(accounts.save(any(SupplierBankAccount.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void theFirstAccountBecomesPrimaryAutomatically() {
        when(suppliers.findById(3L)).thenReturn(Optional.of(supplier));
        when(accounts.findBySupplierIdAndActiveTrueOrderByPrimaryDescIdAsc(3L)).thenReturn(List.of());
        when(accounts.findBySupplierIdAndPrimaryTrue(3L)).thenReturn(List.of());
        givenSaveReturnsItsArgument();

        SupplierBankAccount saved = service.add(3L, request(" BCA ", " 123 ", null, null));

        assertThat(saved.isPrimary()).isTrue();
        assertThat(saved.getBankName()).isEqualTo("BCA");
        assertThat(saved.getAccountNumber()).isEqualTo("123");
        assertThat(saved.getAccountHolder()).isEqualTo("PT Fresh");
    }

    @Test
    void aSecondAccountIsNotPrimaryUnlessAskedAndItDemotesTheOldOne() {
        SupplierBankAccount old = existing(10L, true);
        when(suppliers.findById(3L)).thenReturn(Optional.of(supplier));
        when(accounts.findBySupplierIdAndActiveTrueOrderByPrimaryDescIdAsc(3L)).thenReturn(List.of(old));
        when(accounts.findBySupplierIdAndPrimaryTrue(3L)).thenReturn(List.of(old));
        givenSaveReturnsItsArgument();

        SupplierBankAccount plain = service.add(3L, request("Mandiri", "222", null, null));
        assertThat(plain.isPrimary()).isFalse();
        assertThat(old.isPrimary()).isTrue();

        SupplierBankAccount main = service.add(3L, request("Mandiri", "333", true, null));
        assertThat(main.isPrimary()).isTrue();
        assertThat(old.isPrimary()).isFalse();
        verify(accounts).saveAndFlush(old);
    }

    @Test
    void aSwitchedOffAccountCannotBePrimary() {
        SupplierBankAccount account = existing(10L, true);
        when(accounts.findById(10L)).thenReturn(Optional.of(account));
        givenSaveReturnsItsArgument();

        SupplierBankAccount saved = service.update(3L, 10L, request("BCA", "111", true, false));

        assertThat(saved.isActive()).isFalse();
        assertThat(saved.isPrimary()).isFalse();
    }

    @Test
    void bankNameAndNumberAreRequired() {
        when(suppliers.findById(3L)).thenReturn(Optional.of(supplier));
        when(accounts.findBySupplierIdAndActiveTrueOrderByPrimaryDescIdAsc(3L)).thenReturn(List.of());

        assertThatThrownBy(() -> service.add(3L, request(" ", "123", null, null)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("Bank name");
        assertThatThrownBy(() -> service.add(3L, request("BCA", null, null, null)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("Account number");
    }

    @Test
    void anAccountOfAnotherSupplierCannotBeEditedThroughThisOne() {
        SupplierBankAccount account = existing(10L, false);
        when(accounts.findById(10L)).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> service.update(99L, 10L, request("BCA", "111", null, null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("different supplier");
    }
}