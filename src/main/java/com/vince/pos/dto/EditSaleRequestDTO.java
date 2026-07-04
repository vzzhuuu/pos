package com.vince.pos.dto;

import com.vince.pos.model.Sale;
import com.vince.pos.model.SaleItem;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class EditSaleRequestDTO {
    private Long saleId;
    private Sale updatedSale;
    private List<Long> removedItemIds;
    private List<SaleItem> updatedItems; // existing items with new quantity/price/discount (must include id)
    private List<SaleItem> newItems; // brand new items to add
}
