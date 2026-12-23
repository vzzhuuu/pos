package com.vince.pos.catalog;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.audit.ChangeList;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final AuditService auditService;

    public ProductService(ProductRepository productRepository,
                          CategoryRepository categoryRepository,
                          AuditService auditService) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.auditService = auditService;
    }

    public List<Product> getAll() {
        return productRepository.findAll();
    }

    public Product getById(Long id) {
        return productRepository.findById(id).orElseThrow();
    }

    public Page<Product> getPaginated(String search, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        if (search == null || search.isEmpty()) {
            return productRepository.findAll(pageable);
        }
        return productRepository.findByNameContainingIgnoreCaseOrCodeContainingIgnoreCase(search, search, pageable);
    }

    // Stock starts at 0 and only ever moves through purchases, sales and stock adjustments.
    // The code is always generated here, and the id is always chosen by the database.
    @Transactional
    public Product create(ProductRequestDTO request) {
        validate(request);
        Category category = findCategory(categoryIdOf(request));

        Product product = new Product();
        product.setCategory(category);
        product.setName(request.getName().trim());
        product.setUnit(request.getUnit() == null ? null : request.getUnit().trim());
        product.setPriceRetail(request.getPriceRetail());
        product.setPriceWholesale(request.getPriceWholesale());
        product.setLowStockThreshold(request.getLowStockThreshold() == null ? 0 : request.getLowStockThreshold());
        product.setAvailable(request.getAvailable() == null || request.getAvailable());
        product.setLeadTime(request.getLeadTime() == null ? 0 : request.getLeadTime());
        product.setHnaPpn(request.getHnaPpn());

        Product saved = productRepository.save(product);
        saved.setCode(codePrefix(category) + String.format("%04d", saved.getId()));
        Product withCode = productRepository.save(saved);

        auditService.record(AuditAction.PRODUCT_CREATED, "Product", withCode.getId(), null,
                withCode.getName() + ", retail " + withCode.getPriceRetail().toPlainString()
                        + ", wholesale " + withCode.getPriceWholesale().toPlainString());
        return withCode;
    }

    // Anything the browser did not send stays as it is. Stock can never be changed here.
    @Transactional
    public Product update(Long id, ProductRequestDTO request) {
        validate(request);
        Product existing = getById(id);

        Long newCategoryId = categoryIdOf(request);
        Category category = newCategoryId == null ? existing.getCategory() : findCategory(newCategoryId);
        String name = request.getName().trim();
        String unit = request.getUnit() == null ? existing.getUnit() : request.getUnit().trim();
        int lowStockThreshold = request.getLowStockThreshold() == null
                ? existing.getLowStockThreshold() : request.getLowStockThreshold();
        boolean available = request.getAvailable() == null ? existing.isAvailable() : request.getAvailable();
        int leadTime = request.getLeadTime() == null ? existing.getLeadTime() : request.getLeadTime();
        BigDecimal hnaPpn = request.getHnaPpn() == null ? existing.getHnaPpn() : request.getHnaPpn();

        ChangeList changes = new ChangeList()
                .add("category", idOf(existing.getCategory()), idOf(category))
                .add("name", existing.getName(), name)
                .add("unit", existing.getUnit(), unit)
                .add("priceRetail", existing.getPriceRetail(), request.getPriceRetail())
                .add("priceWholesale", existing.getPriceWholesale(), request.getPriceWholesale())
                .add("lowStockThreshold", existing.getLowStockThreshold(), lowStockThreshold)
                .add("available", existing.isAvailable(), available)
                .add("leadTime", existing.getLeadTime(), leadTime)
                .add("hnaPpn", existing.getHnaPpn(), hnaPpn);
        if (changes.isEmpty()) {
            return existing;
        }

        existing.setCategory(category);
        existing.setName(name);
        existing.setUnit(unit);
        existing.setPriceRetail(request.getPriceRetail());
        existing.setPriceWholesale(request.getPriceWholesale());
        existing.setLowStockThreshold(lowStockThreshold);
        existing.setAvailable(available);
        existing.setLeadTime(leadTime);
        existing.setHnaPpn(hnaPpn);
        Product saved = productRepository.save(existing);

        auditService.record(AuditAction.PRODUCT_UPDATED, "Product", saved.getId(), null,
                saved.getName() + ": " + changes);
        return saved;
    }

    @Transactional
    public void delete(Long id) {
        Product product = getById(id);
        try {
            productRepository.delete(product);
            productRepository.flush();   // forces the database check here, so we can catch it
        } catch (DataIntegrityViolationException e) {
            throw new ValidationException("This product has sales, purchases or stock history and cannot be deleted");
        }
        auditService.record(AuditAction.PRODUCT_DELETED, "Product", id, null, product.getName());
    }

    private void validate(ProductRequestDTO request) {
        if (request.getName() == null || request.getName().trim().isEmpty())
            throw new ValidationException("Product name cannot be empty");
        if (request.getPriceRetail() == null)
            throw new ValidationException("Retail price is required");
        if (request.getPriceWholesale() == null)
            throw new ValidationException("Wholesale price is required");
        if (request.getPriceRetail().signum() < 0)
            throw new ValidationException("Retail price cannot be negative");
        if (request.getPriceWholesale().signum() < 0)
            throw new ValidationException("Wholesale price cannot be negative");
        if (request.getLowStockThreshold() != null && request.getLowStockThreshold() < 0)
            throw new ValidationException("Low stock threshold cannot be negative");
        if (request.getLeadTime() != null && request.getLeadTime() < 0)
            throw new ValidationException("Lead time cannot be negative");
        if (request.getHnaPpn() != null && request.getHnaPpn().signum() < 0)
            throw new ValidationException("HNA + PPN cannot be negative");
    }

    private Long categoryIdOf(ProductRequestDTO request) {
        return request.getCategory() == null ? null : request.getCategory().getId();
    }

    private Category findCategory(Long id) {
        if (id == null) return null;
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ValidationException("Unknown category"));
    }

    private Long idOf(Category category) {
        return category == null ? null : category.getId();
    }

    private String codePrefix(Category category) {
        if (category == null || category.getPrefix() == null || category.getPrefix().isEmpty()) {
            return "PRD";
        }
        return category.getPrefix().toUpperCase();
    }
}