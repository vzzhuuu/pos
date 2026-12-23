package com.vince.pos.payments.supplierpayments;

import com.vince.pos.security.ApprovalDTO;

import java.math.BigDecimal;
import java.util.List;

/**
 * Money paid to one supplier. Each invoice may carry an amount; one without an amount
 * is filled automatically, oldest invoice first, from what is left of the total.
 */
public record SupplierPaymentRequestDTO(Long supplierId, List<Invoice> invoices,
                                        List<SupplierPaymentLineRequestDTO> lines,
                                        String note, String idempotencyKey, ApprovalDTO approval) {
    public record Invoice(Long payableId, BigDecimal amount) {
    }
}