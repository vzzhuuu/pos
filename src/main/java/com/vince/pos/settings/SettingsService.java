package com.vince.pos.settings;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

@Service
public class SettingsService {

    private final SettingsRepository settingsRepository;
    private final AuditService auditService;

    public SettingsService(SettingsRepository settingsRepository, AuditService auditService) {
        this.settingsRepository = settingsRepository;
        this.auditService = auditService;
    }

    public List<Settings> getAll() {
        return settingsRepository.findAll();
    }

    public Settings getById(Long id) {
        return settingsRepository.findById(id).orElseThrow();
    }

    @Transactional
    public Settings update(Long id, Settings updated) {
        validate(updated);
        Settings existing = getById(id);

        StringBuilder changes = new StringBuilder();
        note(changes, "shopName", existing.getShopName(), updated.getShopName());
        note(changes, "taxPercentage", existing.getTaxPercentage(), updated.getTaxPercentage());
        note(changes, "lowStockDefaultThreshold", existing.getLowStockDefaultThreshold(), updated.getLowStockDefaultThreshold());
        note(changes, "receiptFooter", existing.getReceiptFooter(), updated.getReceiptFooter());
        note(changes, "reorderBufferDays", existing.getReorderBufferDays(), updated.getReorderBufferDays());
        note(changes, "nearExpiryDays", existing.getNearExpiryDays(), updated.getNearExpiryDays());
        note(changes, "currencySymbol", existing.getCurrencySymbol(), updated.getCurrencySymbol());

        existing.setShopName(updated.getShopName());
        existing.setTaxPercentage(updated.getTaxPercentage());
        existing.setLowStockDefaultThreshold(updated.getLowStockDefaultThreshold());
        existing.setReceiptFooter(updated.getReceiptFooter());
        existing.setReorderBufferDays(updated.getReorderBufferDays());
        existing.setNearExpiryDays(updated.getNearExpiryDays());
        existing.setCurrencySymbol(updated.getCurrencySymbol());
        Settings saved = settingsRepository.save(existing);

        if (changes.length() > 0) {
            auditService.record(AuditAction.SETTINGS_CHANGED, "Settings", id, "Settings updated",
                    changes.toString().trim());
        }
        return saved;
    }

    private void validate(Settings settings) {
        if (settings.getShopName() == null || settings.getShopName().trim().isEmpty())
            throw new ValidationException("Shop name cannot be empty");
        BigDecimal tax = settings.getTaxPercentage();
        if (tax == null || tax.signum() < 0 || tax.compareTo(BigDecimal.valueOf(100)) > 0)
            throw new ValidationException("Tax must be between 0 and 100");
        if (settings.getNearExpiryDays() < 1 || settings.getNearExpiryDays() > 730)
            throw new ValidationException("Near-expiry days must be between 1 and 730");
    }

    // 10.0 and 10.00 are the same tax rate, so money is compared by value, not by how it is written
    private void note(StringBuilder changes, String field, Object before, Object after) {
        boolean same = (before instanceof BigDecimal b1 && after instanceof BigDecimal b2)
                ? b1.compareTo(b2) == 0
                : Objects.equals(before, after);
        if (!same) {
            changes.append(field).append(": ").append(before).append(" -> ").append(after).append("; ");
        }
    }
}