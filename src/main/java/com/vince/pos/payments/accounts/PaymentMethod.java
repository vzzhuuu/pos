package com.vince.pos.payments.accounts;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "payment_methods")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentMethod {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String code;
    private String name;
    private String methodType;      // CASH, BANK, CHEQUE_GIRO, OTHER
    private boolean needsReference;
    private boolean needsAccount;
    private boolean needsChequeInfo;

    @Enumerated(EnumType.STRING)
    private PaymentDirection direction = PaymentDirection.BOTH;

    private boolean active = true;

    /** Can this method be used for the wanted direction? BOTH as the wish means "no filter". */
    public boolean usableFor(PaymentDirection wanted) {
        if (wanted == PaymentDirection.IN) return direction.allowsIn();
        if (wanted == PaymentDirection.OUT) return direction.allowsOut();
        return true;
    }
}