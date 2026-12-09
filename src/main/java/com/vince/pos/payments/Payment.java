package com.vince.pos.payments;

import com.vince.pos.partners.Customer;
import com.vince.pos.shared.DocumentStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** One receipt. Its number never changes, even when the sale it paid is corrected. */
@Entity
@Table(name = "payments")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Payment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String receiptNumber;

    @ManyToOne
    @JoinColumn(name = "customer_id")
    private Customer customer;

    @ManyToOne
    @JoinColumn(name = "method_id")
    private PaymentMethod method;

    @ManyToOne
    @JoinColumn(name = "account_id")
    private PaymentAccount account;

    private BigDecimal amount;
    private LocalDateTime paidAt;
    private String reference;
    private String chequeNumber;
    private LocalDate chequeDueDate;
    private String note;

    @Enumerated(EnumType.STRING)
    private DocumentStatus status = DocumentStatus.POSTED;

    private Long reversalOfId;
    private String createdBy;
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "idempotency_key", length = 64, updatable = false)
    private String idempotencyKey;
}