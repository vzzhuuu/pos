package com.vince.pos.inventory;

import com.vince.pos.settings.HppMethod;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HppServiceTest {

    @Mock private ProductBatchRepository batchRepository;
    @InjectMocks private HppService service;

    private ProductBatch batch(String buyPrice, int remaining) {
        ProductBatch batch = new ProductBatch();
        batch.setBuyPrice(new BigDecimal(buyPrice));
        batch.setQuantityRemaining(remaining);
        return batch;
    }

    // Product 5 has these batches with stock left, oldest purchase first
    private void givenInStock(ProductBatch... oldestFirst) {
        when(batchRepository.findByProductIdAndQuantityRemainingGreaterThanOrderByPurchaseDateAscIdAsc(5L, 0))
                .thenReturn(List.of(oldestFirst));
    }

    private void givenLastPurchase(ProductBatch batch) {
        when(batchRepository.findFirstByProductIdOrderByPurchaseDateDescIdDesc(5L))
                .thenReturn(Optional.ofNullable(batch));
    }

    @Test
    void fifoUsesTheOldestBatchStillInStock() {
        givenInStock(batch("3800", 4), batch("4050", 10));

        assertThat(service.hppLive(5L, HppMethod.FIFO)).isEqualByComparingTo("3800");
    }

    @Test
    void lifoUsesTheNewestBatchStillInStock() {
        givenInStock(batch("3800", 4), batch("4050", 10));

        assertThat(service.hppLive(5L, HppMethod.LIFO)).isEqualByComparingTo("4050");
    }

    @Test
    void averageIsWeightedByTheUnitsLeft() {
        givenInStock(batch("3800", 4), batch("4050", 10));   // (4 x 3800 + 10 x 4050) / 14

        assertThat(service.hppLive(5L, HppMethod.AVERAGE)).isEqualByComparingTo("3978.57");
    }

    @Test
    void lastPurchaseUsesTheLatestPurchaseEvenIfItIsSoldOut() {
        givenLastPurchase(batch("4100", 0));

        assertThat(service.hppLive(5L, HppMethod.LAST_PURCHASE)).isEqualByComparingTo("4100");
        verify(batchRepository, never())
                .findByProductIdAndQuantityRemainingGreaterThanOrderByPurchaseDateAscIdAsc(anyLong(), anyInt());
    }

    @Test
    void withNoStockLeftTheLastPurchasePriceIsUsed() {
        givenInStock();
        givenLastPurchase(batch("4100", 0));

        assertThat(service.hppLive(5L, HppMethod.FIFO)).isEqualByComparingTo("4100");
    }

    @Test
    void aProductThatWasNeverBoughtHasNoHpp() {
        givenInStock();
        givenLastPurchase(null);

        assertThat(service.hppLive(5L, HppMethod.AVERAGE)).isNull();
    }

    @Test
    void aBatchPriceWithFourDecimalsIsShownWithTwo() {
        givenInStock(batch("3.3333", 6));

        assertThat(service.hppLive(5L, HppMethod.FIFO)).isEqualByComparingTo("3.33");
    }

    @Test
    void aMissingMethodIsRefused() {
        assertThatThrownBy(() -> service.hppLive(5L, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}