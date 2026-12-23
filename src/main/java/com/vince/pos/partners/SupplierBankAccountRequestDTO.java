package com.vince.pos.partners;

public record SupplierBankAccountRequestDTO(String bankName, String accountNumber, String accountHolder,
                                            Boolean primary, Boolean active) {
}