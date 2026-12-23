package com.vince.pos.pharmacy;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.audit.ChangeList;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ProductCompositionService {

    private final ProductCompositionRepository linkRepository;
    private final CompositionRepository compositionRepository;
    private final ProductRepository productRepository;
    private final AuditService auditService;

    public ProductCompositionService(ProductCompositionRepository linkRepository,
                                     CompositionRepository compositionRepository,
                                     ProductRepository productRepository,
                                     AuditService auditService) {
        this.linkRepository = linkRepository;
        this.compositionRepository = compositionRepository;
        this.productRepository = productRepository;
        this.auditService = auditService;
    }

    public List<Composition> list(Long productId) {
        findProduct(productId);
        Set<Long> ids = idsOf(linkRepository.findByProductId(productId));
        return ids.isEmpty() ? List.of() : sortedByName(compositionRepository.findAllById(ids));
    }

    // Makes the product's compositions exactly the list sent. A composition that is switched off
    // cannot be added, but a product that already has it keeps it.
    @Transactional
    public List<Composition> set(Long productId, ProductCompositionsRequestDTO request) {
        Product product = findProduct(productId);
        if (request.compositionIds() == null)
            throw new ValidationException("Send the list of composition ids (an empty list clears it)");
        if (request.compositionIds().stream().anyMatch(Objects::isNull))
            throw new ValidationException("Unknown composition");

        Set<Long> wanted = new LinkedHashSet<>(request.compositionIds());
        List<ProductComposition> links = linkRepository.findByProductId(productId);
        Set<Long> current = idsOf(links);

        Set<Long> everything = new LinkedHashSet<>(current);
        everything.addAll(wanted);
        Map<Long, Composition> byId = new HashMap<>();
        if (!everything.isEmpty()) {
            for (Composition composition : compositionRepository.findAllById(everything)) {
                byId.put(composition.getId(), composition);
            }
        }

        for (Long id : wanted) {
            Composition composition = byId.get(id);
            if (composition == null)
                throw new ValidationException("Unknown composition");
            if (!current.contains(id) && !composition.isActive())
                throw new ValidationException("\"" + composition.getName() + "\" is switched off and cannot be added");
        }

        ChangeList changes = new ChangeList()
                .add("compositions", namesOf(current, byId), namesOf(wanted, byId));
        if (!changes.isEmpty()) {
            for (ProductComposition link : links) {
                if (!wanted.contains(link.getCompositionId())) {
                    linkRepository.delete(link);
                }
            }
            for (Long id : wanted) {
                if (!current.contains(id)) {
                    linkRepository.save(new ProductComposition(null, productId, id));
                }
            }
            auditService.record(AuditAction.PRODUCT_UPDATED, "Product", productId, null,
                    product.getName() + ": " + changes);
        }
        return sortedByName(wanted.stream().map(byId::get).toList());
    }

    private Product findProduct(Long productId) {
        return productRepository.findById(productId)
                .orElseThrow(() -> new ValidationException("Unknown product"));
    }

    private Set<Long> idsOf(List<ProductComposition> links) {
        return links.stream()
                .map(ProductComposition::getCompositionId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private List<Composition> sortedByName(Collection<Composition> compositions) {
        return compositions.stream()
                .sorted(Comparator.comparing(Composition::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    // "Caffeine, Paracetamol" for the audit text; null when there are none, so it shows as "(none)"
    private String namesOf(Set<Long> ids, Map<Long, Composition> byId) {
        String names = ids.stream()
                .map(byId::get)
                .filter(Objects::nonNull)
                .map(Composition::getName)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.joining(", "));
        return names.isEmpty() ? null : names;
    }
}