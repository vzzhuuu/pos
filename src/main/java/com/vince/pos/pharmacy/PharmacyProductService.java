package com.vince.pos.pharmacy;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.audit.ChangeList;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PharmacyProductService {

    private final PharmacyProductInfoRepository infoRepository;
    private final ProductRepository productRepository;
    private final AuditService auditService;

    public PharmacyProductService(PharmacyProductInfoRepository infoRepository,
                                  ProductRepository productRepository,
                                  AuditService auditService) {
        this.infoRepository = infoRepository;
        this.productRepository = productRepository;
        this.auditService = auditService;
    }

    public PharmacyProductDTO get(Long productId) {
        findProduct(productId);
        ProductType type = infoRepository.findById(productId)
                .map(PharmacyProductInfo::getProductType)
                .orElse(null);
        return new PharmacyProductDTO(type);
    }

    // Sending no type clears it. Sending the type it already has changes and audits nothing.
    @Transactional
    public PharmacyProductDTO set(Long productId, PharmacyProductDTO request) {
        Product product = findProduct(productId);
        PharmacyProductInfo existing = infoRepository.findById(productId).orElse(null);
        ProductType before = existing == null ? null : existing.getProductType();
        ProductType after = request.productType();

        ChangeList changes = new ChangeList().add("productType", before, after);
        if (changes.isEmpty()) {
            return new PharmacyProductDTO(before);
        }

        if (after == null) {
            infoRepository.delete(existing);
        } else if (existing == null) {
            infoRepository.save(new PharmacyProductInfo(productId, after));
        } else {
            existing.setProductType(after);
            infoRepository.save(existing);
        }

        auditService.record(AuditAction.PRODUCT_UPDATED, "Product", productId, null,
                product.getName() + ": " + changes);
        return new PharmacyProductDTO(after);
    }

    private Product findProduct(Long productId) {
        return productRepository.findById(productId)
                .orElseThrow(() -> new ValidationException("Unknown product"));
    }
}