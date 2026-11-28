package com.vince.pos.purchasing;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PurchaseItemService {

    private final PurchaseItemRepository purchaseItemRepository;

    public PurchaseItemService(PurchaseItemRepository purchaseItemRepository) {
        this.purchaseItemRepository = purchaseItemRepository;
    }

    public List<PurchaseItem> getAll() {
        return purchaseItemRepository.findAll();
    }

    public PurchaseItem getById(Long id) {
        return purchaseItemRepository.findById(id).orElseThrow();
    }

    public List<PurchaseItem> getByPurchaseId(Long purchaseId) {
        return purchaseItemRepository.findByPurchaseId(purchaseId);
    }
}