package com.vince.pos.repository;

import com.vince.pos.model.Debt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DebtRepository extends JpaRepository<Debt, Long> {
    List<Debt>findByPaymentStatusNot(com.vince.pos.model.PaymentStatus status);
}
