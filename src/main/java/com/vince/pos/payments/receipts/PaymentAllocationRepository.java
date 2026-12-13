package com.vince.pos.payments.receipts;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PaymentAllocationRepository extends JpaRepository<PaymentAllocation, Long> {
    List<PaymentAllocation> findByDebtId(Long debtId);
    List<PaymentAllocation> findByPaymentId(Long paymentId);
    List<PaymentAllocation> findByDebtIdOrderByIdAsc(Long debtId);
}