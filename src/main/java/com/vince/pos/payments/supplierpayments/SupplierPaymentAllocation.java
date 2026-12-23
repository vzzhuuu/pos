package com.vince.pos.payments.supplierpayments;

import com.vince.pos.payments.payables.Payable;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** How much of one supplier payment went to one payable. */
@Entity
@Table(name = "supplier_payment_allocations")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SupplierPaymentAllocation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "payment_id")
    private SupplierPayment payment;

    @ManyToOne
    @JoinColumn(name = "payable_id")
    private Payable payable;

    private BigDecimal amount;
}