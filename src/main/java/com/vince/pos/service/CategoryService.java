package com.vince.pos.service;

import com.vince.pos.exception.ValidationException;
import com.vince.pos.model.Category;
import com.vince.pos.repository.CategoryRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;

    public CategoryService(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    public List<Category> getAll() {
        return categoryRepository.findAll();
    }

    public Category getById(Long id) {
        return categoryRepository.findById(id).orElseThrow();
    }

    public Category create(Category category) {
        validateCategory(category);
        return categoryRepository.save(category);
    }

    public Category update(Long id, Category updated) {
        validateCategory(updated);
        Category existing = getById(id);
        existing.setName(updated.getName());
        existing.setPrefix(updated.getPrefix().toUpperCase());
        return categoryRepository.save(existing);
    }

    public void delete(Long id) {
        categoryRepository.deleteById(id);
    }

    private void validateCategory(Category category) {
        if (category.getName() == null || category.getName().trim().isEmpty())
            throw new ValidationException("Category name cannot be empty");
        if (category.getPrefix() == null || category.getPrefix().trim().isEmpty())
            throw new ValidationException("Category prefix cannot be empty");
    }
}
