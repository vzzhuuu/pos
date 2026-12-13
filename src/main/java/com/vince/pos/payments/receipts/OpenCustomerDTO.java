package com.vince.pos.payments.receipts;

import java.math.BigDecimal;

/** A customer who still owes money: how much, over how many invoices. */
public record OpenCustomerDTO(Long customerId, String name, BigDecimal remaining, Long invoices) {
}