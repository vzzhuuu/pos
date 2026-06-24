package com.vince.pos.service;

import com.vince.pos.model.SaleItem;
import com.vince.pos.repository.SaleItemRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SaleItemService {

    private final SaleItemRepository saleItemRepository;

    public SaleItemService(SaleItemRepository saleItemRepository) {
        this.saleItemRepository = saleItemRepository;
    }

    public List<SaleItem> getAll() {
        return saleItemRepository.findAll();
    }

    public SaleItem getById(Long id) {
        return saleItemRepository.findById(id).orElseThrow();
    }

    public SaleItem create(SaleItem saleItem) {
        return saleItemRepository.save(saleItem);
    }

    public SaleItem update(Long id, SaleItem updated) {
        SaleItem existing = getById(id);
        existing.setSale(updated.getSale());
        existing.setProduct(updated.getProduct());
        existing.setBatch(updated.getBatch());
        existing.setQuantity(updated.getQuantity());
        existing.setUnitPrice(updated.getUnitPrice());
        existing.setDiscount(updated.getDiscount());
        existing.setSubtotal(updated.getSubtotal());
        return saleItemRepository.save(existing);
    }

    public void delete(Long id) {
        saleItemRepository.deleteById(id);
    }
}
