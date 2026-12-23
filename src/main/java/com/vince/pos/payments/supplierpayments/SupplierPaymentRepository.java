package com.vince.pos.payments.supplierpayments;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SupplierPaymentRepository extends JpaRepository<SupplierPayment, Long> {
    Optional<SupplierPayment> findByPaymentNumber(String paymentNumber);
    Optional<SupplierPayment> findByIdempotencyKey(String key);
}