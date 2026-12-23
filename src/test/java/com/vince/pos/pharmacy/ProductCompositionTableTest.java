package com.vince.pos.pharmacy;

import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles({"local", "test"})
class ProductCompositionTableTest {

    @Autowired private ProductRepository productRepository;
    @Autowired private CompositionRepository compositionRepository;
    @Autowired private ProductCompositionRepository linkRepository;
    @Autowired private EntityManager entityManager;

    private Product savedProduct() {
        Product product = new Product();
        product.setName("Panadol Extra");
        return productRepository.saveAndFlush(product);
    }

    private Composition savedComposition(String name) {
        return compositionRepository.saveAndFlush(new Composition(null, name, true));
    }

    @Test
    void aLinkComesBackWithItsProduct() {
        Product product = savedProduct();
        Composition caffeine = savedComposition("Caffeine");
        linkRepository.saveAndFlush(new ProductComposition(null, product.getId(), caffeine.getId()));
        entityManager.clear();

        List<ProductComposition> links = linkRepository.findByProductId(product.getId());

        assertThat(links).hasSize(1);
        assertThat(links.get(0).getCompositionId()).isEqualTo(caffeine.getId());
    }

    @Test
    void theSameCompositionCannotBeLinkedTwiceToOneProduct() {
        Product product = savedProduct();
        Composition caffeine = savedComposition("Caffeine");
        linkRepository.saveAndFlush(new ProductComposition(null, product.getId(), caffeine.getId()));

        assertThatThrownBy(() -> linkRepository.saveAndFlush(
                new ProductComposition(null, product.getId(), caffeine.getId())))
                .hasRootCauseInstanceOf(java.sql.SQLException.class);
    }

    @Test
    void deletingTheProductRemovesItsLinks() {
        Product product = savedProduct();
        Composition caffeine = savedComposition("Caffeine");
        linkRepository.saveAndFlush(new ProductComposition(null, product.getId(), caffeine.getId()));

        productRepository.delete(product);
        productRepository.flush();
        entityManager.clear();

        assertThat(linkRepository.findByProductId(product.getId())).isEmpty();
    }

    @Test
    void aLinkToACompositionThatDoesNotExistIsRefused() {
        Product product = savedProduct();

        assertThatThrownBy(() -> linkRepository.saveAndFlush(
                new ProductComposition(null, product.getId(), 999_999L)))
                .hasRootCauseInstanceOf(java.sql.SQLException.class);
    }
}