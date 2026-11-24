package com.vince.pos.inventory;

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
}