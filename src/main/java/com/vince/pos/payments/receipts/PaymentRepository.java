package com.vince.pos.payments.receipts;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByReceiptNumber(String receiptNumber);
    java.util.Optional<Payment> findByIdempotencyKey(String key);
}