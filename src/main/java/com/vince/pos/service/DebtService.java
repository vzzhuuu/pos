package com.vince.pos.service;

import com.vince.pos.exception.ValidationException;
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

    public Debt create(Debt debt) {
        validateDebt(debt);
        return debtRepository.save(debt);
    }

    public Debt update(Long id, Debt updated) {
        validateDebt(updated);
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

    private void validateDebt(Debt debt) {
        if (debt.getAmountOwed() < 0)
            throw new ValidationException("Amount owed cannot be negative");
        if (debt.getAmountPaid() < 0)
            throw new ValidationException("Amount paid cannot be negative");
        if (debt.getAmountPaid() > debt.getAmountOwed())
            throw new ValidationException("Amount paid cannot exceed amount owed");
    }
}
