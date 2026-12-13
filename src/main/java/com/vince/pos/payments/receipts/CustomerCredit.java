package com.vince.pos.payments.receipts;

import com.vince.pos.partners.Customer;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Money a customer paid beyond their invoices, held by the shop as an advance.
 * One row per receipt that left something over. What is still available is amount minus used.
 */
@Entity
@Table(name = "customer_credits")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerCredit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "customer_id")
    private Customer customer;

    @ManyToOne
    @JoinColumn(name = "payment_id")
    private Payment payment;

    private BigDecimal amount;
    private BigDecimal used = BigDecimal.ZERO;
    private LocalDateTime createdAt = LocalDateTime.now();

    public BigDecimal getAvailable() {
        return amount.subtract(used);
    }
}