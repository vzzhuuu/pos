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
public class SaleRequestDTO {
    private Sale sale;
    private List<SaleItem> items;
}
