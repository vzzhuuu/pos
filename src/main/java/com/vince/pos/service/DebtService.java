package com.vince.pos.service;

import com.vince.pos.model.Debt;
import com.vince.pos.repository.DebtRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DebtService {

    private final DebtRepository debtRepository;

    public DebtService(DebtRepository debtRepository) {
        this.debtRepository = debtRepository;
    }

    public List<Debt> getAll() {
        return debtRepository.findAll();
    }

    public Debt getById(Long id) {
        return debtRepository.findById(id).orElseThrow();
    }

    public Debt create(Debt Debt) {
        return debtRepository.save(Debt);
    }

    public Debt update(Long id, Debt updated) {
        Debt existing = getById(id);
        existing.setSale(updated.getSale());
        existing.setCustomer(updated.getCustomer());
        existing.setAmountOwed(updated.getAmountOwed());
        existing.setAmountPaid(updated.getAmountPaid());
        existing.setDueDate(updated.getDueDate());
        existing.setPaymentStatus(updated.getPaymentStatus());
        return debtRepository.save(existing);
    }

    public void delete(Long id) {
        debtRepository.deleteById(id);
    }
}
