package com.vince.pos.payments.accounts;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** One of the shop's own bank accounts. Just a record the owner keeps up to date. */
@Entity
@Table(name = "payment_accounts")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentAccount {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private String bankName;
    private String accountNumber;
    private String accountHolder;

    @Column(name = "is_primary")
    private boolean primary;

    private boolean active = true;
}