package com.vince.pos.payments.payables;

import java.math.BigDecimal;

/** A supplier we still owe money to: how much, over how many invoices. */
public record OpenSupplierDTO(Long supplierId, String name, BigDecimal remaining, Long invoices) {
}