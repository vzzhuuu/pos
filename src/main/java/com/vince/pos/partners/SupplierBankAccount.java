package com.vince.pos.partners;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A bank account we can pay a supplier into. A supplier can have several; one is the default. */
@Entity
@Table(name = "supplier_bank_accounts")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SupplierBankAccount {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "supplier_id")
    private Supplier supplier;

    private String bankName;
    private String accountNumber;
    private String accountHolder;

    @Column(name = "is_primary")
    private boolean primary;

    private boolean active = true;
}