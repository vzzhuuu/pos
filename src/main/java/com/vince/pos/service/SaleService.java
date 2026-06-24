package com.vince.pos.service;

import com.vince.pos.model.Sale;
import com.vince.pos.repository.SaleRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SaleService {

    private final SaleRepository saleRepository;

    public SaleService(SaleRepository saleRepository) {
        this.saleRepository = saleRepository;
    }

    public List<Sale> getAll() {
        return saleRepository.findAll();
    }

    public Sale getById(Long id) {
        return saleRepository.findById(id).orElseThrow();
    }

    public Sale create(Sale sale) {
        return saleRepository.save(sale);
    }

    public Sale update(Long id, Sale updated) {
        Sale existing = getById(id);
        existing.setUser(updated.getUser());
        existing.setCustomer(updated.getCustomer());
        existing.setTotal(updated.getTotal());
        existing.setTax(updated.getTax());
        existing.setDiscount(updated.getDiscount());
        existing.setFinalAmount(updated.getFinalAmount());
        existing.setPaymentStatus(updated.getPaymentStatus());
        existing.setDate(updated.getDate());
        existing.setModified(true);
        return saleRepository.save(existing);
    }

    public void delete(Long id) {
        saleRepository.deleteById(id);
    }
}
