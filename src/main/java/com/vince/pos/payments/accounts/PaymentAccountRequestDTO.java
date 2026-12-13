package com.vince.pos.payments.accounts;

public record PaymentAccountRequestDTO(String name, String bankName, String accountNumber,
                                       String accountHolder, Boolean primary, Boolean active) {
}