package com.vince.pos.payments.debts;

import com.vince.pos.partners.Customer;
import com.vince.pos.payments.PaymentStatus;
import com.vince.pos.sales.Sale;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "debts")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Debt {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "sale_id")
    private Sale sale;

    @ManyToOne
    @JoinColumn(name = "customer_id")
    private Customer customer;

    private BigDecimal amountOwed = BigDecimal.ZERO;
    private BigDecimal amountPaid = BigDecimal.ZERO;
    private LocalDateTime dueDate;

    @Enumerated(EnumType.STRING)
    private PaymentStatus paymentStatus;
}
