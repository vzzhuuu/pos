package com.vince.pos.service;

import com.vince.pos.exception.ValidationException;
import com.vince.pos.model.PurchaseItem;
import com.vince.pos.repository.PurchaseItemRepository;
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

    public PurchaseItem create(PurchaseItem purchaseItem) {
        validatePurchaseItem(purchaseItem);
        return purchaseItemRepository.save(purchaseItem);
    }

    public PurchaseItem update(Long id, PurchaseItem updated) {
        validatePurchaseItem(updated);
        PurchaseItem existing = getById(id);
        existing.setPurchase(updated.getPurchase());
        existing.setProduct(updated.getProduct());
        existing.setProductUnit(updated.getProductUnit());
        existing.setBasePrice(updated.getBasePrice());
        existing.setSupplierDiscount(updated.getSupplierDiscount());
        existing.setDiscountType(updated.getDiscountType());
        existing.setQuantity(updated.getQuantity());
        existing.setBuyPrice(updated.getBuyPrice());
        existing.setTax(updated.getTax());
        existing.setSubtotal(updated.getSubtotal());
        existing.setExpiryDate(updated.getExpiryDate());
        return purchaseItemRepository.save(existing);
    }

    public void delete(Long id) {
        purchaseItemRepository.deleteById(id);
    }

    private void validatePurchaseItem(PurchaseItem item) {
        if (item.getQuantity() <= 0)
            throw new ValidationException("Quantity must be greater than 0");
        if (item.getBuyPrice() < 0)
            throw new ValidationException("Buy price cannot be negative");
        if (item.getSubtotal() < 0)
            throw new ValidationException("Subtotal cannot be negative");
    }
}
