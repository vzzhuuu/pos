package com.vince.pos.partners;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class SupplierBankAccountService {

    private final SupplierBankAccountRepository accounts;
    private final SupplierRepository suppliers;
    private final AuditService auditService;

    public SupplierBankAccountService(SupplierBankAccountRepository accounts, SupplierRepository suppliers,
                                      AuditService auditService) {
        this.accounts = accounts;
        this.suppliers = suppliers;
        this.auditService = auditService;
    }

    /** Active accounts only, main one first: what a payment screen offers. */
    public List<SupplierBankAccount> getActive(Long supplierId) {
        return accounts.findBySupplierIdAndActiveTrueOrderByPrimaryDescIdAsc(supplierId);
    }

    /** Every account, including switched-off ones, for the supplier page. */
    public List<SupplierBankAccount> getAll(Long supplierId) {
        return accounts.findBySupplierIdOrderByPrimaryDescIdAsc(supplierId);
    }

    @Transactional
    public SupplierBankAccount add(Long supplierId, SupplierBankAccountRequestDTO request) {
        Supplier supplier = suppliers.findById(supplierId)
                .orElseThrow(() -> new ValidationException("Supplier not found"));
        SupplierBankAccount account = new SupplierBankAccount();
        account.setSupplier(supplier);

        boolean firstActive = accounts.findBySupplierIdAndActiveTrueOrderByPrimaryDescIdAsc(supplierId).isEmpty();
        apply(account, request, firstActive);

        SupplierBankAccount saved = accounts.save(account);
        auditService.record(AuditAction.SUPPLIER_BANK_ACCOUNT_ADDED, "Supplier", supplierId, null,
                supplier.getName() + ": " + saved.getBankName() + " " + saved.getAccountNumber() + " added");
        return saved;
    }

    @Transactional
    public SupplierBankAccount update(Long supplierId, Long accountId, SupplierBankAccountRequestDTO request) {
        SupplierBankAccount account = accounts.findById(accountId)
                .orElseThrow(() -> new ValidationException("Bank account not found"));
        if (!account.getSupplier().getId().equals(supplierId)) {
            throw new ValidationException("That bank account belongs to a different supplier");
        }
        apply(account, request, false);

        SupplierBankAccount saved = accounts.save(account);
        auditService.record(AuditAction.SUPPLIER_BANK_ACCOUNT_UPDATED, "Supplier", supplierId, null,
                account.getSupplier().getName() + ": " + saved.getBankName() + " " + saved.getAccountNumber()
                        + (saved.isActive() ? " updated" : " switched off"));
        return saved;
    }

    private void apply(SupplierBankAccount account, SupplierBankAccountRequestDTO request, boolean makePrimary) {
        String bankName = text(request.bankName(), "Bank name", 100);
        String number = text(request.accountNumber(), "Account number", 50);
        if (bankName == null) throw new ValidationException("Bank name is required");
        if (number == null) throw new ValidationException("Account number is required");
        account.setBankName(bankName);
        account.setAccountNumber(number);
        account.setAccountHolder(text(request.accountHolder(), "Account holder", 100));

        boolean active = request.active() == null || request.active();
        boolean primary = active && (makePrimary || Boolean.TRUE.equals(request.primary()));
        account.setActive(active);
        account.setPrimary(primary);

        if (primary) {   // only one account is the main one: switch the old one off first
            for (SupplierBankAccount other : accounts.findBySupplierIdAndPrimaryTrue(account.getSupplier().getId())) {
                if (!other.getId().equals(account.getId())) {
                    other.setPrimary(false);
                    accounts.saveAndFlush(other);   // flush now, or the database sees two primaries for a moment
                }
            }
        }
    }

    private static String text(String value, String label, int maxLength) {
        if (value == null || value.isBlank()) return null;
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new ValidationException(label + " is too long (maximum " + maxLength + " characters)");
        }
        return trimmed;
    }
}