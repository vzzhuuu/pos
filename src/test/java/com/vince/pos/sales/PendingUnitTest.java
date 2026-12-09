package com.vince.pos.sales;

import com.vince.pos.salesrules.PendingUnits;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PendingUnitTest {

    @Test
    void rowsBecomeALookupById() {
        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[]{1L, 5L});
        rows.add(new Object[]{2, 3});          // the database may hand back other number types

        Map<Long, Long> result = PendingUnits.byId(rows);

        assertThat(result).containsEntry(1L, 5L).containsEntry(2L, 3L).hasSize(2);
    }

    @Test
    void noRowsGiveAnEmptyLookup() {
        assertThat(PendingUnits.byId(new ArrayList<>())).isEmpty();
    }
}