package com.vince.pos.sales;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DebtRepository extends JpaRepository<Debt, Long> {
    List<Debt>findByPaymentStatusNot(PaymentStatus status);
    java.util.Optional<Debt> findBySaleId(Long saleId);
}
