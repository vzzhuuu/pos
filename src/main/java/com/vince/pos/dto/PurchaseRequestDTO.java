package com.vince.pos.dto;

import com.vince.pos.model.Purchase;
import com.vince.pos.model.PurchaseItem;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PurchaseRequestDTO {
    private Purchase purchase;
    private List<PurchaseItem> items;
}
