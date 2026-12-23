package com.vince.pos.inventory;

import com.vince.pos.settings.HppMethod;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

// "HPP live": what one base unit of a product costs right now, from the batches on hand.
// It is only a number to look at (margin indicators); a sale still records the cost of the batch it took.
@Service
public class HppService {

    private final ProductBatchRepository batchRepository;

    public HppService(ProductBatchRepository batchRepository) {
        this.batchRepository = batchRepository;
    }

    // Null when the product was never bought. With no stock left, every method uses the last purchase price.
    public BigDecimal hppLive(Long productId, HppMethod method) {
        if (method == null) {
            throw new IllegalArgumentException("HPP method is required");
        }
        if (method != HppMethod.LAST_PURCHASE) {
            List<ProductBatch> inStock = batchRepository
                    .findByProductIdAndQuantityRemainingGreaterThanOrderByPurchaseDateAscIdAsc(productId, 0);
            if (!inStock.isEmpty()) {
                if (method == HppMethod.FIFO) {
                    return money(inStock.get(0).getBuyPrice());
                }
                if (method == HppMethod.LIFO) {
                    return money(inStock.get(inStock.size() - 1).getBuyPrice());
                }
                return average(inStock);
            }
        }
        return batchRepository.findFirstByProductIdOrderByPurchaseDateDescIdDesc(productId)
                .map(batch -> money(batch.getBuyPrice()))
                .orElse(null);
    }

    // Total cost of the units left divided by the units left
    private BigDecimal average(List<ProductBatch> batches) {
        BigDecimal cost = BigDecimal.ZERO;
        long units = 0;
        for (ProductBatch batch : batches) {
            cost = cost.add(batch.getBuyPrice().multiply(BigDecimal.valueOf(batch.getQuantityRemaining())));
            units += batch.getQuantityRemaining();
        }
        return cost.divide(BigDecimal.valueOf(units), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}