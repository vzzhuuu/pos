package com.vince.pos.payments.supplierpayments;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** One supplier payment with everything needed to print it. */
public record SupplierPaymentDetailDTO(Long paymentId, String paymentNumber, LocalDateTime paidAt, String status,
                                       Long supplierId, String supplierName, BigDecimal total,
                                       String createdBy, String note,
                                       LocalDateTime reversedAt, String reversedBy, String reverseReason,
                                       List<Invoice> invoices, List<Method> methods, BigDecimal remainingAfter) {

    /** One invoice this payment went to, as it looked just before and just after. */
    public record Invoice(Long payableId, String invoice, LocalDateTime purchaseDate, BigDecimal total,
                          BigDecimal paidBefore, BigDecimal paidNow, BigDecimal remainingAfter,
                          List<String> earlierPayments) {
    }

    /** One way the payment was made. shop* is where the money left from; to* is the supplier account copy. */
    public record Method(String method, String shopAccount, String shopBank, String shopAccountNumber,
                         String toBank, String toAccountNumber, String toAccountHolder,
                         BigDecimal amount, String reference, String chequeNumber, LocalDate chequeDueDate) {
    }
}