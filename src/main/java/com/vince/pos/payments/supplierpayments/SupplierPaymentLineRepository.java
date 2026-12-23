package com.vince.pos.payments.supplierpayments;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SupplierPaymentLineRepository extends JpaRepository<SupplierPaymentLine, Long> {
    List<SupplierPaymentLine> findByPaymentId(Long paymentId);
}