package com.vince.pos.catalog;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.audit.ChangeList;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final AuditService auditService;

    public CategoryService(CategoryRepository categoryRepository, AuditService auditService) {
        this.categoryRepository = categoryRepository;
        this.auditService = auditService;
    }

    public List<Category> getAll() {
        return categoryRepository.findAll();
    }

    public Category getById(Long id) {
        return categoryRepository.findById(id).orElseThrow();
    }

    @Transactional
    public Category create(CategoryRequestDTO request) {
        validate(request);
        Category category = new Category();
        category.setName(request.getName().trim());
        category.setPrefix(cleanPrefix(request));
        Category saved = categoryRepository.save(category);

        auditService.record(AuditAction.CATEGORY_CREATED, "Category", saved.getId(), null,
                saved.getName() + ", prefix " + saved.getPrefix());
        return saved;
    }

    // Changing the prefix only affects product codes made from now on; existing codes stay as they are
    @Transactional
    public Category update(Long id, CategoryRequestDTO request) {
        validate(request);
        Category existing = getById(id);
        String name = request.getName().trim();
        String prefix = cleanPrefix(request);

        ChangeList changes = new ChangeList()
                .add("name", existing.getName(), name)
                .add("prefix", existing.getPrefix(), prefix);
        if (changes.isEmpty()) {
            return existing;
        }

        existing.setName(name);
        existing.setPrefix(prefix);
        Category saved = categoryRepository.save(existing);

        auditService.record(AuditAction.CATEGORY_UPDATED, "Category", saved.getId(), null,
                saved.getName() + ": " + changes);
        return saved;
    }

    @Transactional
    public void delete(Long id) {
        Category category = getById(id);
        try {
            categoryRepository.delete(category);
            categoryRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ValidationException("This category has products and cannot be deleted");
        }
        auditService.record(AuditAction.CATEGORY_DELETED, "Category", id, null, category.getName());
    }

    private void validate(CategoryRequestDTO request) {
        if (request.getName() == null || request.getName().trim().isEmpty())
            throw new ValidationException("Category name cannot be empty");
        if (request.getPrefix() == null || request.getPrefix().trim().isEmpty())
            throw new ValidationException("Category prefix cannot be empty");
        if (!cleanPrefix(request).matches("[A-Z0-9]{1,6}"))
            throw new ValidationException("Prefix must be 1 to 6 letters or digits");
    }

    private String cleanPrefix(CategoryRequestDTO request) {
        return request.getPrefix().trim().toUpperCase();
    }
}