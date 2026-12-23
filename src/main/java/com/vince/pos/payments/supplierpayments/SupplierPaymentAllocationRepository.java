package com.vince.pos.payments.supplierpayments;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SupplierPaymentAllocationRepository extends JpaRepository<SupplierPaymentAllocation, Long> {
    List<SupplierPaymentAllocation> findByPaymentId(Long paymentId);
    List<SupplierPaymentAllocation> findByPayableIdOrderByIdAsc(Long payableId);
}