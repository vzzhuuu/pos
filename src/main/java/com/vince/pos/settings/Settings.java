package com.vince.pos.settings;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Entity
@Table(name = "settings")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Settings {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String shopName;
    private BigDecimal taxPercentage  = BigDecimal.ZERO;
    private int lowStockDefaultThreshold;
    private String receiptFooter;
    private int reorderBufferDays = 2;
    private int nearExpiryDays = 90;
    private String currencySymbol = "$";

    @Enumerated(EnumType.STRING)
    private HppMethod hppMethod = HppMethod.FIFO;

    @Enumerated(EnumType.STRING)
    private RopMethod ropMethod = RopMethod.MANUAL;
}
