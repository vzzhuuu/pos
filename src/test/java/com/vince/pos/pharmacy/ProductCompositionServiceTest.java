package com.vince.pos.pharmacy;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductCompositionServiceTest {

    @Mock private ProductCompositionRepository linkRepository;
    @Mock private CompositionRepository compositionRepository;
    @Mock private ProductRepository productRepository;
    @Mock private AuditService auditService;
    @InjectMocks private ProductCompositionService service;

    private final Composition caffeine = new Composition(1L, "Caffeine", true);
    private final Composition paracetamol = new Composition(2L, "Paracetamol", true);

    private void givenProduct5() {
        Product product = new Product();
        product.setId(5L);
        product.setName("Panadol");
        when(productRepository.findById(5L)).thenReturn(Optional.of(product));
    }

    // Product 5 already has these compositions
    private List<ProductComposition> givenLinks(Long... compositionIds) {
        List<ProductComposition> links = new ArrayList<>();
        long linkId = 100;
        for (Long compositionId : compositionIds) {
            links.add(new ProductComposition(linkId++, 5L, compositionId));
        }
        when(linkRepository.findByProductId(5L)).thenReturn(links);
        return links;
    }

    private void givenCompositions(Set<Long> asked, Composition... found) {
        when(compositionRepository.findAllById(asked)).thenReturn(List.of(found));
    }

    @Test
    void theListShowsTheLinkedCompositionsByName() {
        givenProduct5();
        givenLinks(2L, 1L);
        givenCompositions(Set.of(1L, 2L), paracetamol, caffeine);

        assertThat(service.list(5L)).extracting(Composition::getName)
                .containsExactly("Caffeine", "Paracetamol");
    }

    @Test
    void aProductWithNoLinksHasAnEmptyList() {
        givenProduct5();
        givenLinks();

        assertThat(service.list(5L)).isEmpty();
        verify(compositionRepository, never()).findAllById(any());
    }

    @Test
    void settingTheListAddsTheNewLinksAndAudits() {
        givenProduct5();
        givenLinks();
        givenCompositions(Set.of(1L, 2L), caffeine, paracetamol);

        List<Composition> result = service.set(5L, new ProductCompositionsRequestDTO(List.of(2L, 1L)));

        ArgumentCaptor<ProductComposition> saved = ArgumentCaptor.forClass(ProductComposition.class);
        verify(linkRepository, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(ProductComposition::getProductId).containsOnly(5L);
        assertThat(saved.getAllValues()).extracting(ProductComposition::getCompositionId)
                .containsExactlyInAnyOrder(1L, 2L);
        assertThat(result).extracting(Composition::getName).containsExactly("Caffeine", "Paracetamol");
        verify(auditService).record(eq(AuditAction.PRODUCT_UPDATED), eq("Product"), eq(5L),
                isNull(), contains("compositions: (none) -> Caffeine, Paracetamol"));
    }

    @Test
    void settingTheListRemovesLinksThatAreNoLongerWanted() {
        givenProduct5();
        List<ProductComposition> links = givenLinks(1L, 2L);
        givenCompositions(Set.of(1L, 2L), caffeine, paracetamol);

        service.set(5L, new ProductCompositionsRequestDTO(List.of(1L)));

        verify(linkRepository).delete(links.get(1));
        verify(linkRepository, never()).save(any());
        verify(auditService).record(eq(AuditAction.PRODUCT_UPDATED), eq("Product"), eq(5L),
                isNull(), contains("compositions: Caffeine, Paracetamol -> Caffeine"));
    }

    @Test
    void aProductKeepsACompositionThatWasSwitchedOffLater() {
        Composition off = new Composition(3L, "Old stuff", false);
        givenProduct5();
        givenLinks(3L);
        givenCompositions(Set.of(1L, 3L), caffeine, off);

        service.set(5L, new ProductCompositionsRequestDTO(List.of(3L, 1L)));

        ArgumentCaptor<ProductComposition> saved = ArgumentCaptor.forClass(ProductComposition.class);
        verify(linkRepository).save(saved.capture());
        assertThat(saved.getValue().getCompositionId()).isEqualTo(1L);
        verify(linkRepository, never()).delete(any());
    }

    @Test
    void aSwitchedOffCompositionCannotBeAddedToAProduct() {
        Composition off = new Composition(3L, "Old stuff", false);
        givenProduct5();
        givenLinks();
        givenCompositions(Set.of(3L), off);

        assertThatThrownBy(() -> service.set(5L, new ProductCompositionsRequestDTO(List.of(3L))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("switched off");

        verify(linkRepository, never()).save(any());
    }

    @Test
    void anUnknownCompositionIsRefusedAndNothingChanges() {
        givenProduct5();
        givenLinks();
        givenCompositions(Set.of(1L, 9L), caffeine);

        assertThatThrownBy(() -> service.set(5L, new ProductCompositionsRequestDTO(List.of(1L, 9L))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Unknown composition");

        verify(linkRepository, never()).save(any());
        verify(linkRepository, never()).delete(any());
    }

    @Test
    void sendingTheSameIdTwiceLinksItOnce() {
        givenProduct5();
        givenLinks();
        givenCompositions(Set.of(1L), caffeine);

        service.set(5L, new ProductCompositionsRequestDTO(List.of(1L, 1L)));

        verify(linkRepository, times(1)).save(any());
    }

    @Test
    void sendingTheSameListAgainChangesAndAuditsNothing() {
        givenProduct5();
        givenLinks(1L, 2L);
        givenCompositions(Set.of(1L, 2L), caffeine, paracetamol);

        service.set(5L, new ProductCompositionsRequestDTO(List.of(2L, 1L)));

        verify(linkRepository, never()).save(any());
        verify(linkRepository, never()).delete(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void anEmptyListClearsTheProduct() {
        givenProduct5();
        List<ProductComposition> links = givenLinks(1L);
        givenCompositions(Set.of(1L), caffeine);

        List<Composition> result = service.set(5L, new ProductCompositionsRequestDTO(List.of()));

        verify(linkRepository).delete(links.get(0));
        assertThat(result).isEmpty();
        verify(auditService).record(eq(AuditAction.PRODUCT_UPDATED), eq("Product"), eq(5L),
                isNull(), contains("compositions: Caffeine -> (none)"));
    }

    @Test
    void aMissingListIsRefusedSoNothingIsWipedByMistake() {
        givenProduct5();

        assertThatThrownBy(() -> service.set(5L, new ProductCompositionsRequestDTO(null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Send the list");

        verifyNoInteractions(linkRepository);
    }

    @Test
    void anUnknownProductIsRefused() {
        when(productRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.set(9L, new ProductCompositionsRequestDTO(List.of(1L))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Unknown product");

        verifyNoInteractions(linkRepository, compositionRepository);
    }
}