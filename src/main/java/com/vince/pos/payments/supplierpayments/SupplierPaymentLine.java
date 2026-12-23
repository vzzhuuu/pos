package com.vince.pos.payments.supplierpayments;

import com.vince.pos.partners.SupplierBankAccount;
import com.vince.pos.payments.accounts.PaymentAccount;
import com.vince.pos.payments.accounts.PaymentMethod;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One way a supplier payment was made: a method, how much, and the details that method needs. */
@Entity
@Table(name = "supplier_payment_lines")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SupplierPaymentLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "payment_id")
    private SupplierPayment payment;

    @ManyToOne
    @JoinColumn(name = "method_id")
    private PaymentMethod method;

    /** The shop's own account the money leaves from. */
    @ManyToOne
    @JoinColumn(name = "account_id")
    private PaymentAccount account;

    /** The supplier account that was picked, kept for tracing. The three fields below are what was true then. */
    @ManyToOne
    @JoinColumn(name = "supplier_account_id")
    private SupplierBankAccount supplierAccount;

    private String toBankName;
    private String toAccountNumber;
    private String toAccountHolder;

    private BigDecimal amount;
    private String reference;
    private String chequeNumber;
    private LocalDate chequeDueDate;
}