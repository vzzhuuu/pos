package com.vince.pos.service;

import com.vince.pos.exception.ValidationException;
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

    public ProductUnit getById(Long id) {
        return productUnitRepository.findById(id).orElseThrow();
    }

    public ProductUnit create(ProductUnit productUnit) {
        validateProductUnit(productUnit);
        if (productUnit.getPrice() == 0 && !productUnit.isBase()) {
            // find base unit for this product
            ProductUnit baseUnit = productUnitRepository.findByProductIdAndIsBaseTrue(productUnit.getProduct().getId());
            if (baseUnit != null) {
                productUnit.setPrice(baseUnit.getPrice() * productUnit.getConversionFactor());
            }
        }
        return productUnitRepository.save(productUnit);
    }

    public ProductUnit update(Long id, ProductUnit updated) {
        validateProductUnit(updated);
        ProductUnit existing = getById(id);
        existing.setProduct(updated.getProduct());
        existing.setUnitName(updated.getUnitName());
        existing.setConversionFactor(updated.getConversionFactor());
        existing.setPrice(updated.getPrice());
        existing.setBase(updated.isBase());
        return productUnitRepository.save(existing);
    }

    public void delete(Long id) {
        productUnitRepository.deleteById(id);
    }

    private void validateProductUnit(ProductUnit unit) {
        if (unit.getConversionFactor() <= 0)
            throw new ValidationException("Conversion factor must be greater than 0");
        if (unit.getPrice() < 0)
            throw new ValidationException("Price cannot be negative");
    }
}
