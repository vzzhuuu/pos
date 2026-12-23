package com.vince.pos.payments.supplierpayments;

import com.vince.pos.partners.Supplier;
import com.vince.pos.shared.DocumentStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** One payment to a supplier: the number, who was paid, the total and when. The methods used are its lines. */
@Entity
@Table(name = "supplier_payments")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SupplierPayment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String paymentNumber;

    @ManyToOne
    @JoinColumn(name = "supplier_id")
    private Supplier supplier;

    private BigDecimal amount;
    private LocalDateTime paidAt;
    private String note;

    @Enumerated(EnumType.STRING)
    private DocumentStatus status = DocumentStatus.POSTED;

    private String createdBy;
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "idempotency_key", length = 64, updatable = false)
    private String idempotencyKey;

    private LocalDateTime reversedAt;
    private String reversedBy;
    private String reverseReason;
}