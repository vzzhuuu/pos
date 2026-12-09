package com.vince.pos.sales;

import com.vince.pos.identity.User;
import com.vince.pos.partners.Customer;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.payments.PaymentTerm;
import com.vince.pos.shared.DocumentStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "sales")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Sale {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne
    @JoinColumn(name = "customer_id")
    private Customer customer;

    private BigDecimal total = BigDecimal.ZERO;
    private BigDecimal tax = BigDecimal.ZERO;
    private BigDecimal discount = BigDecimal.ZERO;
    private BigDecimal finalAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    private PaymentStatus paymentStatus;
    private LocalDateTime date;
    private boolean isModified;

    @Enumerated(EnumType.STRING)
    private PaymentTerm paymentTerm;
    private String saleCode;

    @Enumerated(EnumType.STRING)
    private DocumentStatus status = DocumentStatus.POSTED;

    private Long reversalOfId;

    @Column(name = "idempotency_key", length = 64, updatable = false)
    private String idempotencyKey;
}
