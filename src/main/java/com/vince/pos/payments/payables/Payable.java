package com.vince.pos.payments.payables;

import com.vince.pos.partners.Supplier;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.purchasing.Purchase;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** What the shop owes a supplier for one purchase. */
@Entity
@Table(name = "payables")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Payable {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "purchase_id")
    private Purchase purchase;

    @ManyToOne
    @JoinColumn(name = "supplier_id")
    private Supplier supplier;

    private BigDecimal amountOwed = BigDecimal.ZERO;
    private BigDecimal amountPaid = BigDecimal.ZERO;
    private LocalDateTime dueDate;

    @Enumerated(EnumType.STRING)
    private PaymentStatus paymentStatus;
}