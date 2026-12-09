package com.vince.pos.salesrules;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.*;
import com.vince.pos.security.ApprovalDTO;
import com.vince.pos.security.ApprovalService;
import com.vince.pos.identity.Permission;
import com.vince.pos.partners.CustomerRepository;
import com.vince.pos.partners.CustomerType;
import com.vince.pos.sales.Sale;
import com.vince.pos.sales.SaleItem;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Service
public class PriceOverrideService {

    private final ProductRepository productRepository;
    private final ProductUnitRepository productUnitRepository;
    private final CustomerRepository customerRepository;
    private final ProductUnitService productUnitService;
    private final ApprovalService approvalService;
    private final AuditService auditService;

    public PriceOverrideService(ProductRepository productRepository,
                                ProductUnitRepository productUnitRepository,
                                CustomerRepository customerRepository,
                                ProductUnitService productUnitService,
                                ApprovalService approvalService,
                                AuditService auditService) {
        this.productRepository = productRepository;
        this.productUnitRepository = productUnitRepository;
        this.customerRepository = customerRepository;
        this.productUnitService = productUnitService;
        this.approvalService = approvalService;
        this.auditService = auditService;
    }

    // Returns what was overridden (empty = nothing). Throws if something was overridden
    // and the person has neither the permission nor a valid manager approval.
    public List<String> authorise(Sale sale, List<SaleItem> items, BigDecimal overallDiscount,
                                  ApprovalDTO approval) {
        List<String> overrides = findOverrides(sale, items, overallDiscount);
        if (!overrides.isEmpty()) {
            approvalService.authorise(Permission.PRICE_OVERRIDE, approval);
        }
        return overrides;
    }

    // Call once the sale is saved, so the entry carries the new sale's id
    public void record(Long saleId, List<String> overrides) {
        if (overrides.isEmpty()) {
            return;
        }
        auditService.record(AuditAction.PRICE_OVERRIDE, "Sale", saleId, null,
                String.join("; ", overrides));
    }

    private List<String> findOverrides(Sale sale, List<SaleItem> items, BigDecimal overallDiscount) {
        boolean wholesale = isWholesale(sale);
        List<String> found = new ArrayList<>();

        for (SaleItem item : items) {
            // Bad lines (no product, no price) are rejected by the normal validation
            if (item.getProduct() == null || item.getProduct().getId() == null
                    || item.getUnitPrice() == null) {
                continue;
            }
            Product product = productRepository.findById(item.getProduct().getId())
                    .orElseThrow(() -> new ValidationException("Product not found"));

            BigDecimal list = listPrice(product, item, wholesale);
            BigDecimal charged = money(item.getUnitPrice());
            if (charged.compareTo(list) != 0) {
                found.add(product.getName() + ": list price " + list + ", charged " + charged);
            }
            if (item.getDiscount() != null && item.getDiscount().signum() > 0) {
                found.add(product.getName() + ": line discount " + money(item.getDiscount()));
            }
        }

        if (overallDiscount != null && overallDiscount.signum() > 0) {
            found.add("overall discount " + money(overallDiscount));
        }
        return found;
    }

    private BigDecimal listPrice(Product product, SaleItem item, boolean wholesale) {
        if (item.getProductUnit() != null && item.getProductUnit().getId() != null) {
            ProductUnit unit = productUnitRepository.findById(item.getProductUnit().getId())
                    .orElseThrow(() -> new ValidationException("Unit not found"));
            if (unit.getProduct() == null || !unit.getProduct().getId().equals(product.getId())) {
                throw new ValidationException("That unit does not belong to this product");
            }
            return money(productUnitService.getEffectivePrice(unit, wholesale));
        }
        return money(wholesale ? product.getPriceWholesale() : product.getPriceRetail());
    }

    private boolean isWholesale(Sale sale) {
        if (sale == null || sale.getCustomer() == null || sale.getCustomer().getId() == null) {
            return false;
        }
        return customerRepository.findById(sale.getCustomer().getId())
                .map(c -> c.getPriceTier() == CustomerType.WHOLESALE)
                .orElse(false);
    }

    private BigDecimal money(BigDecimal value) {
        BigDecimal v = value == null ? BigDecimal.ZERO : value;
        return v.setScale(2, RoundingMode.HALF_UP);
    }
}