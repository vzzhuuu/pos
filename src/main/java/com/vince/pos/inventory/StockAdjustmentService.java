package com.vince.pos.inventory;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.identity.User;
import com.vince.pos.identity.UserRepository;
import com.vince.pos.shared.ListPaging;
import com.vince.pos.shared.PageResponse;
import com.vince.pos.shared.exception.ValidationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class StockAdjustmentService {

    private final StockAdjustmentRepository stockAdjustmentRepository;
    private final ProductBatchRepository productBatchRepository;
    private final ProductRepository productRepository;
    private final InventoryMovementRepository inventoryMovementRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public StockAdjustmentService(StockAdjustmentRepository stockAdjustmentRepository,
                                  ProductBatchRepository productBatchRepository,
                                  ProductRepository productRepository,
                                  InventoryMovementRepository inventoryMovementRepository,
                                  UserRepository userRepository,
                                  AuditService auditService) {
        this.stockAdjustmentRepository = stockAdjustmentRepository;
        this.productBatchRepository = productBatchRepository;
        this.productRepository = productRepository;
        this.inventoryMovementRepository = inventoryMovementRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    public List<StockAdjustment> getAll() {
        return stockAdjustmentRepository.findAll();
    }

    public StockAdjustment getById(Long id) {
        return stockAdjustmentRepository.findById(id).orElseThrow();
    }

    public PageResponse<StockAdjustmentHistoryDTO> history(Long productId, int page, int size) {
        return PageResponse.of(stockAdjustmentRepository
                .findByProductIdOrderByDateDescIdDesc(productId, ListPaging.page(page, size))
                .map(StockAdjustmentHistoryDTO::from));
    }

    // The batches a person can adjust for one product (those with stock left)
    public List<ProductBatch> getBatchesToAdjust(Long productId) {
        return productBatchRepository.findInStockBatches(productId);
    }

    // The only way stock is adjusted. Past adjustments are never edited or deleted:
    // a mistake is corrected by making another adjustment.
    @Transactional
    public StockAdjustment adjust(StockAdjustmentRequestDTO request) {
        validate(request);

        ProductBatch batch = productBatchRepository.findById(request.getBatchId())
                .orElseThrow(() -> new ValidationException("Unknown batch"));
        int change = request.getQuantityChange();
        int after = batch.getQuantityRemaining() + change;
        if (after < 0) {
            throw new ValidationException("Only " + batch.getQuantityRemaining()
                    + " left in this batch, so you cannot remove " + (-change));
        }

        User user = currentUser();
        Product product = batch.getProduct();

        batch.setQuantityRemaining(after);
        productBatchRepository.save(batch);
        product.setStock(product.getStock() + change);
        productRepository.save(product);

        StockAdjustment adjustment = new StockAdjustment();
        adjustment.setProduct(product);
        adjustment.setBatch(batch);
        adjustment.setUser(user);
        adjustment.setQuantityChange(change);
        adjustment.setReason(request.getReason().name());
        adjustment.setNote(request.getNote() == null || request.getNote().trim().isEmpty()
                ? null : request.getNote().trim());
        adjustment.setDate(LocalDateTime.now());
        StockAdjustment saved = stockAdjustmentRepository.save(adjustment);

        InventoryMovement movement = new InventoryMovement();
        movement.setProduct(product);
        movement.setBatch(batch);
        movement.setMovementType(MovementType.ADJUSTMENT);
        movement.setQuantityChange(change);
        movement.setUnitCost(batch.getBuyPrice());
        movement.setReferenceType("STOCK_ADJUSTMENT");
        movement.setReferenceId(saved.getId());
        movement.setUser(user);
        movement.setNote(saved.getNote());
        inventoryMovementRepository.save(movement);

        auditService.record(AuditAction.STOCK_ADJUSTED, "StockAdjustment", saved.getId(),
                request.getReason().name(),
                product.getName() + ", batch " + batch.getId() + ": " + (change > 0 ? "+" : "") + change);
        return saved;
    }

    private void validate(StockAdjustmentRequestDTO request) {
        if (request.getBatchId() == null)
            throw new ValidationException("Choose a batch");
        int change = request.getQuantityChange();
        if (change == 0)
            throw new ValidationException("Quantity change cannot be zero");
        AdjustmentReason reason = request.getReason();
        if (reason == null)
            throw new ValidationException("Choose a reason");
        if (reason.onlyRemoves() && change > 0)
            throw new ValidationException(reason + " can only remove stock");
        if (reason.onlyAdds() && change < 0)
            throw new ValidationException(reason + " can only add stock");
        String note = request.getNote();
        if (reason == AdjustmentReason.OTHER && (note == null || note.trim().isEmpty()))
            throw new ValidationException("A note is required when the reason is OTHER");
        if (note != null && note.length() > 255)
            throw new ValidationException("Note is too long (255 characters at most)");
    }

    private User currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            throw new ValidationException("You must be logged in to adjust stock");
        }
        return userRepository.findByUsername(auth.getName())
                .orElseThrow(() -> new ValidationException("You must be logged in to adjust stock"));
    }
}