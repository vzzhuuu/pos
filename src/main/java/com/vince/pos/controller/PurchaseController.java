package com.vince.pos.controller;

import com.vince.pos.dto.PurchaseRequestDTO;
import com.vince.pos.model.Purchase;
import com.vince.pos.service.PurchaseService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/purchases")
public class PurchaseController {

    private final PurchaseService purchaseService;

    public PurchaseController(PurchaseService purchaseService) {
        this.purchaseService = purchaseService;
    }

    @GetMapping
    public List<Purchase> getAll() {
        return purchaseService.getAll();
    }

    @GetMapping("/{id}")
    public Purchase getById(@PathVariable Long id) {
        return purchaseService.getById(id);
    }

    @PostMapping
    public Purchase post(@RequestBody Purchase purchase) {
        return purchaseService.create(purchase);
    }

    @PutMapping("/{id}")
    public Purchase put(@PathVariable Long id, @RequestBody Purchase purchase) {
        return purchaseService.update(id, purchase);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        purchaseService.delete(id);
    }

    @PostMapping("/complete")
    public Purchase createComplete(@RequestBody PurchaseRequestDTO request) {
        return purchaseService.createWithItems(request);
    }
}
