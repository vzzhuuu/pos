package com.vince.pos.payments.accounts;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class PaymentAccountService {

    private final PaymentAccountRepository repository;
    private final AuditService auditService;

    public PaymentAccountService(PaymentAccountRepository repository, AuditService auditService) {
        this.repository = repository;
        this.auditService = auditService;
    }

    /** Accounts a cashier can pick when taking a payment. */
    public List<PaymentAccount> getActive() {
        return repository.findByActiveTrueOrderByNameAsc();
    }

    /** Every account, including switched-off ones, for the settings page. */
    public List<PaymentAccount> getAll() {
        return repository.findAllByOrderByNameAsc();
    }

    @Transactional
    public PaymentAccount create(PaymentAccountRequestDTO request) {
        PaymentAccount account = new PaymentAccount();
        apply(account, request);
        PaymentAccount saved = repository.save(account);
        auditService.record(AuditAction.PAYMENT_ACCOUNT_CREATED, "PaymentAccount", saved.getId(), null,
                "Shop account " + saved.getName() + " added");
        return saved;
    }

    @Transactional
    public PaymentAccount update(Long id, PaymentAccountRequestDTO request) {
        PaymentAccount account = repository.findById(id).orElseThrow();
        apply(account, request);
        PaymentAccount saved = repository.save(account);
        auditService.record(AuditAction.PAYMENT_ACCOUNT_UPDATED, "PaymentAccount", id, null,
                "Shop account " + saved.getName() + (saved.isActive() ? " updated" : " switched off"));
        return saved;
    }

    private void apply(PaymentAccount account, PaymentAccountRequestDTO request) {
        String name = text(request.name(), "Account name", 100);
        if (name == null) {
            throw new ValidationException("Account name is required");
        }
        account.setName(name);
        account.setBankName(text(request.bankName(), "Bank name", 100));
        account.setAccountNumber(text(request.accountNumber(), "Account number", 50));
        account.setAccountHolder(text(request.accountHolder(), "Account holder", 100));

        boolean active = request.active() == null || request.active();
        boolean primary = active && Boolean.TRUE.equals(request.primary());
        account.setActive(active);
        account.setPrimary(primary);

        if (primary) {   // only one account is the main one
            for (PaymentAccount other : repository.findByPrimaryTrue()) {
                if (!other.getId().equals(account.getId())) {
                    other.setPrimary(false);
                    repository.save(other);
                }
            }
        }
    }

    private static String text(String value, String label, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new ValidationException(label + " is too long (maximum " + maxLength + " characters)");
        }
        return trimmed;
    }
}