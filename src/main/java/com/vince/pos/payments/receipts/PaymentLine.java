package com.vince.pos.payments.receipts;

import com.vince.pos.payments.accounts.PaymentAccount;
import com.vince.pos.payments.accounts.PaymentMethod;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One way a receipt was paid: a method, how much, and the details that method needs. */
@Entity
@Table(name = "payment_lines")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "payment_id")
    private Payment payment;

    @ManyToOne
    @JoinColumn(name = "method_id")
    private PaymentMethod method;

    @ManyToOne
    @JoinColumn(name = "account_id")
    private PaymentAccount account;

    private BigDecimal amount;
    private String reference;
    private String chequeNumber;
    private LocalDate chequeDueDate;
}