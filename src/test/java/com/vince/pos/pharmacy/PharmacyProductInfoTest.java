package com.vince.pos.pharmacy;

import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles({"local", "test"})
class PharmacyProductInfoTest {

    @Autowired private ProductRepository productRepository;
    @Autowired private PharmacyProductInfoRepository infoRepository;
    @Autowired private EntityManager entityManager;

    private Product savedProduct() {
        Product product = new Product();
        product.setName("Amoxicillin 500");
        return productRepository.saveAndFlush(product);
    }

    @Test
    void theTypeSurvivesASaveAndReload() {
        Product product = savedProduct();
        infoRepository.saveAndFlush(new PharmacyProductInfo(product.getId(), ProductType.ETC));
        entityManager.clear();

        PharmacyProductInfo reloaded = infoRepository.findById(product.getId()).orElseThrow();
        assertThat(reloaded.getProductType()).isEqualTo(ProductType.ETC);
    }

    @Test
    void aRowForAProductThatDoesNotExistIsRefused() {
        assertThatThrownBy(() -> infoRepository.saveAndFlush(new PharmacyProductInfo(999_999L, ProductType.OTC)))
                .hasRootCauseInstanceOf(java.sql.SQLException.class);
    }

    @Test
    void deletingTheProductTakesItsRowWithIt() {
        Product product = savedProduct();
        infoRepository.saveAndFlush(new PharmacyProductInfo(product.getId(), ProductType.OTC));

        productRepository.delete(product);
        productRepository.flush();
        entityManager.clear();

        assertThat(infoRepository.findById(product.getId())).isEmpty();
    }
}