package com.vince.pos.payments.receipts;

import com.vince.pos.partners.Customer;
import com.vince.pos.shared.DocumentStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** One receipt: the number, who paid, the total and when. The methods used are its lines. */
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

    private BigDecimal amount;
    private LocalDateTime paidAt;
    private String note;

    @Enumerated(EnumType.STRING)
    private DocumentStatus status = DocumentStatus.POSTED;

    private Long reversalOfId;
    private String createdBy;
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "idempotency_key", length = 64, updatable = false)
    private String idempotencyKey;

    private LocalDateTime reversedAt;
    private String reversedBy;
    private String reverseReason;
}