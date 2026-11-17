package com.vince.pos.sales;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReturnRequestDTO {
    private Long saleId;
    private Long saleItemId;
    private int returnQuantity;
    private String reason;
}
