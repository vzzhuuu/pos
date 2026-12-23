package com.vince.pos.settings;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.audit.ChangeList;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class CostingSettingsService {

    private final SettingsRepository settingsRepository;
    private final AuditService auditService;

    public CostingSettingsService(SettingsRepository settingsRepository, AuditService auditService) {
        this.settingsRepository = settingsRepository;
        this.auditService = auditService;
    }

    // What the rest of the app asks. With no settings row, the plain defaults apply.
    public HppMethod hppMethod() {
        return current().map(Settings::getHppMethod).orElse(HppMethod.FIFO);
    }

    public RopMethod ropMethod() {
        return current().map(Settings::getRopMethod).orElse(RopMethod.MANUAL);
    }

    @Transactional
    public Settings update(Long id, CostingSettingsRequestDTO request) {
        Settings existing = settingsRepository.findById(id)
                .orElseThrow(() -> new ValidationException("Unknown settings"));
        HppMethod hppMethod = request.hppMethod() == null ? existing.getHppMethod() : request.hppMethod();
        RopMethod ropMethod = request.ropMethod() == null ? existing.getRopMethod() : request.ropMethod();

        ChangeList changes = new ChangeList()
                .add("hppMethod", existing.getHppMethod(), hppMethod)
                .add("ropMethod", existing.getRopMethod(), ropMethod);
        if (changes.isEmpty()) {
            return existing;
        }

        existing.setHppMethod(hppMethod);
        existing.setRopMethod(ropMethod);
        Settings saved = settingsRepository.save(existing);

        auditService.record(AuditAction.SETTINGS_CHANGED, "Settings", id, "Settings updated",
                changes.toString());
        return saved;
    }

    private Optional<Settings> current() {
        return settingsRepository.findAll().stream().findFirst();
    }
}