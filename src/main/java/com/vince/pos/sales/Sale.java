package com.vince.pos.sales;

import com.vince.pos.identity.User;
import com.vince.pos.partners.Customer;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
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

    private double total;
    private double tax;
    private double discount;
    private double finalAmount;

    @Enumerated(EnumType.STRING)
    private PaymentStatus paymentStatus;
    private LocalDateTime date;
    private boolean isModified;

    @Enumerated(EnumType.STRING)
    private PaymentTerm paymentTerm;
    private String saleCode;
}
