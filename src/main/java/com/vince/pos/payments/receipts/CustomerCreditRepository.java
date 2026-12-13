package com.vince.pos.payments.receipts;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface CustomerCreditRepository extends JpaRepository<CustomerCredit, Long> {

    /** Credits with something left, oldest first (the order they should be used in). */
    @Query("SELECT c FROM CustomerCredit c WHERE c.customer.id = :customerId AND c.used < c.amount ORDER BY c.id")
    List<CustomerCredit> findAvailable(@Param("customerId") Long customerId);

    /** What the shop still holds for this customer. */
    @Query("SELECT COALESCE(SUM(c.amount - c.used), 0) FROM CustomerCredit c WHERE c.customer.id = :customerId")
    BigDecimal balanceFor(@Param("customerId") Long customerId);

    List<CustomerCredit> findByPaymentId(Long paymentId);
}