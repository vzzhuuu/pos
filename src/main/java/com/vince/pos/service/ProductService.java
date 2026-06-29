package com.vince.pos.service;

import com.vince.pos.model.Category;
import com.vince.pos.model.Product;
import com.vince.pos.repository.CategoryRepository;
import com.vince.pos.repository.ProductRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;

    public ProductService(ProductRepository productRepository, CategoryRepository categoryRepository) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
    }

    public List<Product> getAll() {
        return productRepository.findAll();
    }

    public Product getById(Long id) {
        return productRepository.findById(id).orElseThrow();
    }

    public Product create(Product product) {
        Product saved = productRepository.save(product);
        if (saved.getCode() == null || saved.getCode().isEmpty()) {
            String prefix = "PRD";
            if (saved.getCategory() != null) {
                Category category = categoryRepository.findById(saved.getCategory().getId()).orElse(null);
                if (category != null && category.getPrefix() != null && !category.getPrefix().isEmpty()) {
                    prefix = category.getPrefix().toUpperCase();
                }
            }
            saved.setCode(prefix + String.format("%04d", saved.getId()));
            return productRepository.save(saved);
        }
        return saved;
    }

    public Product update(Long id, Product updated) {
        Product existing = getById(id);
        existing.setCategory(updated.getCategory());
        existing.setName(updated.getName());
        existing.setUnit(updated.getUnit());
        existing.setSellPrice(updated.getSellPrice());
        existing.setPriceRetail(updated.getPriceRetail());
        existing.setPriceWholesale(updated.getPriceWholesale());
        existing.setStock(updated.getStock());
        existing.setLowStockThreshold(updated.getLowStockThreshold());
        existing.setAvailable(updated.isAvailable());
        existing.setLeadTime(updated.getLeadTime());
        return productRepository.save(existing);
    }

    public void delete(Long id) {
        productRepository.deleteById(id);
    }
}
