package com.vince.pos.service;

import com.vince.pos.exception.ValidationException;
import com.vince.pos.model.Product;
import com.vince.pos.model.ProductUnit;
import com.vince.pos.repository.ProductUnitRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ProductUnitService {

    private final ProductUnitRepository productUnitRepository;

    public ProductUnitService(ProductUnitRepository producUnitRepository) {
        this.productUnitRepository = producUnitRepository;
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

    private void validateProductUnit(ProductUnit unit) {
        if (unit.getConversionFactor() <= 0)
            throw new ValidationException("Conversion factor must be greater than 0");
        if (unit.getOverridePrice() != null && unit.getOverridePrice() < 0)
            throw new ValidationException("Price cannot be negative");
    }

    public ProductUnit create(ProductUnit productUnit) {
        validateProductUnit(productUnit);
        return productUnitRepository.save(productUnit);
    }

    public ProductUnit update(Long id, ProductUnit updated) {
        validateProductUnit(updated);
        ProductUnit existing = getById(id);
        existing.setProduct(updated.getProduct());
        existing.setUnitName(updated.getUnitName());
        existing.setConversionFactor(updated.getConversionFactor());
        existing.setOverridePrice(updated.getOverridePrice());
        return productUnitRepository.save(existing);
    }

    public void delete(Long id) {
        productUnitRepository.deleteById(id);
    }

    // Calculate effective price for a unit given customer tier
    public double getEffectivePrice(ProductUnit unit, boolean isWholesale) {
        if (unit.getOverridePrice() != null) {
            return unit.getOverridePrice();
        }
        Product product = unit.getProduct();
        double basePrice = isWholesale ? product.getPriceWholesale() : product.getPriceRetail();
        return basePrice * unit.getConversionFactor();
    }
}
