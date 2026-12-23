package com.vince.pos.payments.supplierpayments;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One way of paying a supplier, as sent by the browser. */
public record SupplierPaymentLineRequestDTO(String methodCode, Long accountId, Long supplierAccountId,
                                            BigDecimal amount, String reference,
                                            String chequeNumber, LocalDate chequeDueDate) {
}