package com.vince.pos.service;

import com.vince.pos.exception.ValidationException;
import com.vince.pos.model.StockAdjustment;
import com.vince.pos.repository.StockAdjustmentRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class StockAdjustmentService {

    private final StockAdjustmentRepository stockAdjustmentRepository;

    public StockAdjustmentService(StockAdjustmentRepository stockAdjustmentRepository) {
        this.stockAdjustmentRepository = stockAdjustmentRepository;
    }

    public List<StockAdjustment> getAll() {
        return stockAdjustmentRepository.findAll();
    }

    public StockAdjustment getById(Long id) {
        return stockAdjustmentRepository.findById(id).orElseThrow();
    }

    public StockAdjustment create(StockAdjustment stockAdjustment) {
        validateStockAdjustment(stockAdjustment);
        return stockAdjustmentRepository.save(stockAdjustment);
    }

    public StockAdjustment update(Long id, StockAdjustment updated) {
        validateStockAdjustment(updated);
        StockAdjustment existing = getById(id);
        existing.setProduct(updated.getProduct());
        existing.setBatch(updated.getBatch());
        existing.setUser(updated.getUser());
        existing.setQuantityChange(updated.getQuantityChange());
        existing.setReason(updated.getReason());
        existing.setNote(updated.getNote());
        existing.setDate(updated.getDate());
        return stockAdjustmentRepository.save(existing);
    }

    public void delete(Long id) {
        stockAdjustmentRepository.deleteById(id);
    }

    private void validateStockAdjustment(StockAdjustment adjustment) {
        if (adjustment.getQuantityChange() == 0)
            throw new ValidationException("Quantity change cannot be zero");
    }
}
