package com.vince.pos.purchasing;

import com.vince.pos.identity.User;
import com.vince.pos.partners.Supplier;
import com.vince.pos.payments.PaymentTerm;
import com.vince.pos.shared.DocumentStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "purchases")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Purchase {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "supplier_id")
    private Supplier supplier;

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user;

    private BigDecimal totalAmount = BigDecimal.ZERO;
    private LocalDateTime date;

    @Enumerated(EnumType.STRING)
    private DocumentStatus status = DocumentStatus.POSTED;

    @Column(name = "idempotency_key", length = 64, updatable = false)
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    private PaymentTerm paymentTerm = PaymentTerm.COD;

    @Column(name = "supplier_invoice_number", length = 50)
    private String supplierInvoiceNumber;

    public Purchase(Long id, Supplier supplier, User user, BigDecimal totalAmount, LocalDateTime date) {
        this(id, supplier, user, totalAmount, date, DocumentStatus.POSTED, null, PaymentTerm.COD, null);    }
}
