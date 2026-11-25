package com.vince.pos.sales;

import com.vince.pos.catalog.Category;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductUnit;
import com.vince.pos.shared.DocumentStatus;
import com.vince.pos.shared.Money;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles({"local", "test"})
class SaleItemRepositoryTest {

    @Autowired private SaleItemRepository saleItemRepository;
    @Autowired private TestEntityManager em;

    private final LocalDateTime start = LocalDateTime.now().minusDays(1);
    private final LocalDateTime end = LocalDateTime.now().plusDays(1);

    private Category category(String name) {
        Category c = new Category();
        c.setName(name);
        return em.persist(c);
    }

    private Product product(String name, Category category) {
        Product p = new Product();
        p.setName(name);
        p.setCategory(category);
        return em.persist(p);
    }

    private Sale sale() {
        Sale s = new Sale();
        s.setDate(LocalDateTime.now());
        return em.persist(s);
    }

    private SaleItem line(Sale sale, Product product, ProductUnit unit, int qty, String subtotal, String cost) {
        SaleItem i = new SaleItem();
        i.setSale(sale);
        i.setProduct(product);
        i.setProductUnit(unit);
        i.setQuantity(qty);
        i.setSubtotal(new BigDecimal(subtotal));
        i.setCost(new BigDecimal(cost));
        return em.persist(i);
    }

    @Test
    void profitByProductGroupsLinesOfTheSameProduct() {
        Product cola = product("Cola", category("Drinks"));
        Sale sale = sale();
        line(sale, cola, null, 2, "8.00", "5.00");
        line(sale, cola, null, 3, "12.00", "7.50");
        em.flush();

        List<Object[]> rows = saleItemRepository.getProfitByProduct(start, end);

        assertThat(rows).hasSize(1);
        Object[] row = rows.get(0);
        assertThat(row[0]).isEqualTo("Cola");
        assertThat(((Number) row[1]).intValue()).isEqualTo(5);
        assertThat(Money.of(row[2])).isEqualByComparingTo("20.00");
        assertThat(Money.of(row[3])).isEqualByComparingTo("12.50");
    }

    @Test
    void profitByCategoryGroupsProductsInTheSameCategory() {
        Category drinks = category("Drinks");
        Category snacks = category("Snacks");
        Sale sale = sale();
        line(sale, product("Cola", drinks), null, 1, "4.00", "2.00");
        line(sale, product("Sprite", drinks), null, 1, "4.00", "2.00");
        line(sale, product("Chips", snacks), null, 1, "3.00", "1.00");
        em.flush();

        List<Object[]> rows = saleItemRepository.getProfitByCategory(start, end);

        assertThat(rows).hasSize(2);
        Object[] drinksRow = rows.stream().filter(r -> r[0].equals("Drinks")).findFirst().orElseThrow();
        assertThat(Money.of(drinksRow[2])).isEqualByComparingTo("8.00");
        assertThat(Money.of(drinksRow[3])).isEqualByComparingTo("4.00");
    }

    @Test
    void quantitySoldIsCountedInBaseUnits() {
        Product cola = product("Cola", category("Drinks"));
        ProductUnit carton = new ProductUnit();
        carton.setProduct(cola);
        carton.setUnitName("Carton");
        carton.setConversionFactor(12);
        em.persist(carton);

        Sale sale = sale();
        SaleItem cartons = line(sale, cola, carton, 2, "40.00", "24.00");   // 2 cartons = 24 bottles
        cartons.setConversionFactor(12);                                    // sold when a carton was 12 bottles
        line(sale, cola, null, 3, "12.00", "6.00");                         // 3 bottles
        em.flush();
        List<Object[]> rows = saleItemRepository.getQuantitySoldByProduct(start, end);

        assertThat(rows).hasSize(1);
        assertThat(((Number) rows.get(0)[1]).intValue()).isEqualTo(27);
    }

    @Test
    void reversedSalesDoNotCountInProfitOrQuantityReports() {
        Product cola = product("Cola", category("Drinks"));
        Sale posted = sale();
        Sale reversed = sale();
        reversed.setStatus(DocumentStatus.REVERSED);
        line(posted, cola, null, 2, "8.00", "4.00");
        line(reversed, cola, null, 10, "40.00", "20.00");
        em.flush();

        List<Object[]> profit = saleItemRepository.getProfitByProduct(start, end);
        assertThat(profit).hasSize(1);
        assertThat(((Number) profit.get(0)[1]).intValue()).isEqualTo(2);
        assertThat(Money.of(profit.get(0)[2])).isEqualByComparingTo("8.00");

        List<Object[]> quantity = saleItemRepository.getQuantitySoldByProduct(start, end);
        assertThat(((Number) quantity.get(0)[1]).intValue()).isEqualTo(2);
    }

    @Test
    void quantitySoldUsesTheFactorSavedOnEachLineNotTheUnitsCurrentFactor() {
        Product cola = product("Cola", category("Drinks"));
        ProductUnit carton = new ProductUnit();
        carton.setProduct(cola);
        carton.setUnitName("Carton");
        carton.setConversionFactor(12);
        em.persist(carton);

        Sale sale = sale();
        SaleItem cartons = line(sale, cola, carton, 2, "40.00", "24.00");
        cartons.setConversionFactor(12);              // sold when a carton was 12 bottles
        em.flush();

        carton.setConversionFactor(24);               // the carton is redefined later
        em.flush();

        List<Object[]> rows = saleItemRepository.getQuantitySoldByProduct(start, end);

        assertThat(((Number) rows.get(0)[1]).intValue()).isEqualTo(24);   // still 2 x 12, not 2 x 24
    }
}