package com.vince.pos.payments.accounts;

/** Which way money can move with a payment method. */
public enum PaymentDirection {
    IN,     // we receive money (customer receipts)
    OUT,    // we pay money (supplier payments)
    BOTH;

    public boolean allowsIn() {
        return this != OUT;
    }

    public boolean allowsOut() {
        return this != IN;
    }
}