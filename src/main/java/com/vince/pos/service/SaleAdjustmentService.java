package com.vince.pos.service;

import com.vince.pos.model.SaleAdjustment;
import com.vince.pos.repository.SaleAdjustmentRepository;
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

    public SaleAdjustment create(SaleAdjustment saleAdjustment) {
        return saleAdjustmentRepository.save(saleAdjustment);
    }

    public SaleAdjustment update(Long id, SaleAdjustment updated) {
        SaleAdjustment existing = getById(id);
        existing.setSale(updated.getSale());
        existing.setUser(updated.getUser());
        existing.setReason(updated.getReason());
        existing.setAdjustedAt(updated.getAdjustedAt());
        return saleAdjustmentRepository.save(existing);
    }

    public void delete(Long id) {
        saleAdjustmentRepository.deleteById(id);
    }
}
