package com.vince.pos.purchasing;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class PurchaseHeaderEditDTO {
    private Long supplierId;        // null = leave the supplier alone
    private LocalDateTime date;     // null = leave the date alone
    private String reason;
}