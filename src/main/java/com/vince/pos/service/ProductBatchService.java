package com.vince.pos.service;

import com.vince.pos.model.ProductBatch;
import com.vince.pos.model.Supplier;
import com.vince.pos.repository.ProductBatchRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ProductBatchService {

    private final ProductBatchRepository productBatchRepository;

    public ProductBatchService(ProductBatchRepository productBatchRepository) {
        this.productBatchRepository = productBatchRepository;
    }

    public List<ProductBatch> getAll() {
        return productBatchRepository.findAll();
    }

    public ProductBatch getById(Long id) {
        return productBatchRepository.findById(id).orElseThrow();
    }

    public ProductBatch create(ProductBatch productBatch) {
        return productBatchRepository.save(productBatch);
    }

    public ProductBatch update(Long id, ProductBatch updated) {
        ProductBatch existing = getById(id);
        existing.setProduct(updated.getProduct());
        existing.setSupplier(updated.getSupplier());
        existing.setQuantity(updated.getQuantity());
        existing.setQuantityRemaining(updated.getQuantityRemaining());
        existing.setBuyPrice(updated.getBuyPrice());
        existing.setPurchaseDate(updated.getPurchaseDate());
        existing.setExpiryDate(updated.getExpiryDate());
        return productBatchRepository.save(existing);
    }

    public void delete(Long id) {
        productBatchRepository.deleteById(id);
    }
}
