package com.vince.pos.payments.receipts;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Everything a printed receipt shows. Part A is the invoices (what each owed before, what this receipt
 * paid, what was left after it); part B is how the money came in, one row per method.
 */
public record ReceiptDetailDTO(Long paymentId, String receiptNumber, LocalDateTime paidAt, String status,
                               Long customerId, String customerName, BigDecimal total, String createdBy,
                               String note, List<Invoice> invoices, List<Method> methods,
                               BigDecimal remainingAfter) {

    /** One invoice this receipt paid. remainingAfter is what was left right after this receipt. */
    public record Invoice(Long debtId, String saleCode, LocalDateTime saleDate, BigDecimal total,
                          BigDecimal paidBefore, BigDecimal paidNow, BigDecimal remainingAfter,
                          List<String> earlierReceipts) {
    }

    /** One way the money came in. */
    public record Method(String method, String account, String bankName, String accountNumber,
                         BigDecimal amount, String reference, String chequeNumber, LocalDate chequeDueDate) {
    }
}