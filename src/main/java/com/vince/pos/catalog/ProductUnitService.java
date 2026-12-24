package com.vince.pos.catalog;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.audit.ChangeList;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class ProductUnitService {

    private final ProductUnitRepository productUnitRepository;
    private final ProductRepository productRepository;
    private final AuditService auditService;

    public ProductUnitService(ProductUnitRepository productUnitRepository,
                              ProductRepository productRepository,
                              AuditService auditService) {
        this.productUnitRepository = productUnitRepository;
        this.productRepository = productRepository;
        this.auditService = auditService;
    }

    public List<ProductUnit> getAll() {
        return productUnitRepository.findAll();
    }

    public List<ProductUnit> getByProductId(Long productId) {
        return productUnitRepository.findByProductId(productId);
    }

    public ProductUnit getById(Long id) {
        return productUnitRepository.findById(id).orElseThrow();
    }

    @Transactional
    public ProductUnit create(ProductUnitRequestDTO request) {
        validate(request);
        if (request.getConversionFactor() == null)
            throw new ValidationException("Conversion factor is required");
        Long productId = productIdOf(request);
        if (productId == null)
            throw new ValidationException("Choose a product");
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ValidationException("Unknown product"));

        String name = request.getUnitName().trim();
        checkNameIsFree(productId, name, null);
        checkNotTheBaseUnit(product, name);

        ProductUnit unit = new ProductUnit();
        unit.setProduct(product);
        unit.setUnitName(name);
        unit.setConversionFactor(request.getConversionFactor());
        unit.setOverridePrice(request.getOverridePrice());
        ProductUnit saved = productUnitRepository.save(unit);

        auditService.record(AuditAction.PRODUCT_UNIT_CREATED, "ProductUnit", saved.getId(), null,
                label(saved) + ", factor " + saved.getConversionFactor());
        return saved;
    }

    // The factor may change: every sale line remembers the factor it was sold with, and purchases
    // store base units on the batch, so history is unaffected. A unit can never move to another product.
    @Transactional
    public ProductUnit update(Long id, ProductUnitRequestDTO request) {
        validate(request);
        ProductUnit existing = getById(id);

        Long newProductId = productIdOf(request);
        Long currentProductId = existing.getProduct() == null ? null : existing.getProduct().getId();
        if (newProductId != null && !newProductId.equals(currentProductId))
            throw new ValidationException("A unit cannot be moved to another product");

        String name = request.getUnitName().trim();
        // Only when the name changes, so an old duplicate can still have its factor or price edited
        if (currentProductId != null && !name.equals(existing.getUnitName())) {
            checkNameIsFree(currentProductId, name, id);
            checkNotTheBaseUnit(existing.getProduct(), name);
        }
        int factor = request.getConversionFactor() == null
                ? existing.getConversionFactor() : request.getConversionFactor();
        BigDecimal price = request.getOverridePrice();   // null clears the override

        ChangeList changes = new ChangeList()
                .add("unitName", existing.getUnitName(), name)
                .add("conversionFactor", existing.getConversionFactor(), factor)
                .add("overridePrice", existing.getOverridePrice(), price);
        if (changes.isEmpty()) {
            return existing;
        }

        existing.setUnitName(name);
        existing.setConversionFactor(factor);
        existing.setOverridePrice(price);
        ProductUnit saved = productUnitRepository.save(existing);

        auditService.record(AuditAction.PRODUCT_UNIT_UPDATED, "ProductUnit", saved.getId(), null,
                label(saved) + ": " + changes);
        return saved;
    }

    @Transactional
    public void delete(Long id) {
        ProductUnit unit = getById(id);
        String label = label(unit);
        try {
            productUnitRepository.delete(unit);
            productUnitRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ValidationException("This unit is used by purchases or sales and cannot be deleted");
        }
        auditService.record(AuditAction.PRODUCT_UNIT_DELETED, "ProductUnit", id, null, label);
    }

    // Calculate effective price for a unit given customer tier
    public BigDecimal getEffectivePrice(ProductUnit unit, boolean isWholesale) {
        if (unit.getOverridePrice() != null) {
            return unit.getOverridePrice();
        }
        Product product = unit.getProduct();
        BigDecimal basePrice = isWholesale ? product.getPriceWholesale() : product.getPriceRetail();
        return basePrice.multiply(BigDecimal.valueOf(unit.getConversionFactor()));
    }

    private void validate(ProductUnitRequestDTO request) {
        if (request.getUnitName() == null || request.getUnitName().trim().isEmpty())
            throw new ValidationException("Unit name cannot be empty");
        if (request.getConversionFactor() != null && request.getConversionFactor() <= 0)
            throw new ValidationException("Conversion factor must be greater than 0");
        if (request.getOverridePrice() != null && request.getOverridePrice().signum() < 0)
            throw new ValidationException("Price cannot be negative");
    }

    // Within one product no two units share a name, whatever the case. ownId is the unit being edited.
    private void checkNameIsFree(Long productId, String name, Long ownId) {
        boolean taken = productUnitRepository.findByProductIdAndUnitNameIgnoreCase(productId, name).stream()
                .anyMatch(other -> !other.getId().equals(ownId));
        if (taken)
            throw new ValidationException("This product already has a unit called \"" + name + "\"");
    }

    // The product's own unit is the base unit (factor 1). It is never listed as a row of its own.
    private void checkNotTheBaseUnit(Product product, String name) {
        if (product.getUnit() != null && product.getUnit().trim().equalsIgnoreCase(name))
            throw new ValidationException("\"" + name + "\" is already this product's base unit");
    }

    private Long productIdOf(ProductUnitRequestDTO request) {
        return request.getProduct() == null ? null : request.getProduct().getId();
    }

    private String label(ProductUnit unit) {
        return (unit.getProduct() == null ? "" : unit.getProduct().getName() + " / ") + unit.getUnitName();
    }
}