package com.vince.pos.purchasing;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class PurchaseExpiryEditDTO {
    private LocalDateTime expiryDate;
    private String reason;
}