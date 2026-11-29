package com.vince.pos.sales;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SaleAdjustmentService {
    private final SaleAdjustmentRepository saleAdjustmentRepository;

    public SaleAdjustmentService(SaleAdjustmentRepository saleAdjustmentRepository) {
        this.saleAdjustmentRepository = saleAdjustmentRepository;
    }

    public List<SaleAdjustment> getAll() {
        return saleAdjustmentRepository.findAll();
    }

    public SaleAdjustment getById(Long id) {
        return saleAdjustmentRepository.findById(id).orElseThrow();
    }

}
