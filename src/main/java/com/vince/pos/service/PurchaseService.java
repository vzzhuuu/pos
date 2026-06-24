package com.vince.pos.service;

import com.vince.pos.model.Purchase;
import com.vince.pos.repository.PurchaseRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PurchaseService {

    private final PurchaseRepository purchaseRepository;

    public PurchaseService(PurchaseRepository purchaseRepository) {
        this.purchaseRepository = purchaseRepository;
    }

    public List<Purchase> getAll() {
        return purchaseRepository.findAll();
    }

    public Purchase getById(Long id) {
        return purchaseRepository.findById(id).orElseThrow();
    }

    public Purchase create(Purchase purchase) {
        return purchaseRepository.save(purchase);
    }

    public Purchase update(Long id, Purchase updated) {
        Purchase existing = getById(id);
        existing.setSupplier(updated.getSupplier());
        existing.setUser(updated.getUser());
        existing.setTotalAmount(updated.getTotalAmount());
        existing.setDate(updated.getDate());
        return purchaseRepository.save(existing);
    }

    public void delete(Long id) {
        purchaseRepository.deleteById(id);
    }
}
