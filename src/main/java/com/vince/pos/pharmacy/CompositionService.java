package com.vince.pos.pharmacy;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.audit.ChangeList;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CompositionService {

    private final CompositionRepository compositionRepository;
    private final AuditService auditService;

    public CompositionService(CompositionRepository compositionRepository, AuditService auditService) {
        this.compositionRepository = compositionRepository;
        this.auditService = auditService;
    }

    public List<Composition> list(boolean activeOnly) {
        return activeOnly
                ? compositionRepository.findByActiveTrueOrderByNameAsc()
                : compositionRepository.findAllByOrderByNameAsc();
    }

    @Transactional
    public Composition create(CompositionRequestDTO request) {
        String name = cleanName(request.name());
        checkNameIsFree(name, null);
        boolean active = request.active() == null || request.active();

        Composition saved = compositionRepository.save(new Composition(null, name, active));

        auditService.record(AuditAction.COMPOSITION_CREATED, "Composition", saved.getId(), null, saved.getName());
        return saved;
    }

    @Transactional
    public Composition update(Long id, CompositionRequestDTO request) {
        Composition existing = compositionRepository.findById(id)
                .orElseThrow(() -> new ValidationException("Unknown composition"));
        String name = request.name() == null ? existing.getName() : cleanName(request.name());
        boolean active = request.active() == null ? existing.isActive() : request.active();
        checkNameIsFree(name, id);

        ChangeList changes = new ChangeList()
                .add("name", existing.getName(), name)
                .add("active", existing.isActive(), active);
        if (changes.isEmpty()) {
            return existing;
        }

        existing.setName(name);
        existing.setActive(active);
        Composition saved = compositionRepository.save(existing);

        auditService.record(AuditAction.COMPOSITION_UPDATED, "Composition", id, null,
                name + ": " + changes);
        return saved;
    }

    // Trim, squeeze runs of spaces, and keep it a sensible length
    private String cleanName(String raw) {
        String name = raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
        if (name.isEmpty())
            throw new ValidationException("Composition name cannot be empty");
        if (name.length() > 255)
            throw new ValidationException("Composition name is too long (255 characters at most)");
        return name;
    }

    // ownId is the composition being edited (null when creating), so it can keep its own name
    private void checkNameIsFree(String name, Long ownId) {
        compositionRepository.findByNameIgnoreCase(name)
                .filter(other -> !other.getId().equals(ownId))
                .ifPresent(other -> {
                    throw new ValidationException("A composition called \"" + other.getName() + "\" already exists");
                });
    }
}