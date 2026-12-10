package com.vince.pos.payments;

public record PaymentAccountRequestDTO(String name, String bankName, String accountNumber,
                                       String accountHolder, Boolean primary, Boolean active) {
}