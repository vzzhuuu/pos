package com.vince.pos.sales;

import com.vince.pos.shared.exception.ValidationException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SaleItemService {

    private final SaleItemRepository saleItemRepository;

    public SaleItemService(SaleItemRepository saleItemRepository) {
        this.saleItemRepository = saleItemRepository;
    }

    public List<SaleItem> getBySaleId(Long saleId) {
        return saleItemRepository.findBySaleId(saleId);
    }

    public SaleItem getById(Long id) {
        return saleItemRepository.findById(id).orElseThrow();
    }
}
