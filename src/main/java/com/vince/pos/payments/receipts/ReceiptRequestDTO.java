package com.vince.pos.payments.receipts;

import com.vince.pos.security.ApprovalDTO;

import java.math.BigDecimal;
import java.util.List;

/**
 * Money received from one customer. Each invoice may carry an amount; one without an amount
 * is filled automatically, oldest invoice first, from what is left of the total.
 */
public record ReceiptRequestDTO(Long customerId, List<Invoice> invoices, List<PaymentLineRequestDTO> lines,
                                String note, String idempotencyKey, ApprovalDTO approval, String overpayment) {

    /** No overpayment choice given: money beyond the invoices is refused, as before. */
    public ReceiptRequestDTO(Long customerId, List<Invoice> invoices, List<PaymentLineRequestDTO> lines,
                             String note, String idempotencyKey, ApprovalDTO approval) {
        this(customerId, invoices, lines, note, idempotencyKey, approval, null);
    }

    public record Invoice(Long debtId, BigDecimal amount) {
    }
}