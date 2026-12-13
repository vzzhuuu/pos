package com.vince.pos.payments.receipts;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One way of paying, as sent by the browser. */
public record PaymentLineRequestDTO(String methodCode, Long accountId, BigDecimal amount,
                                    String reference, String chequeNumber, LocalDate chequeDueDate) {
}