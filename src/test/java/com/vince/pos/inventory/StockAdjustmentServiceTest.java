package com.vince.pos.inventory;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.catalog.Product;
import com.vince.pos.catalog.ProductRepository;
import com.vince.pos.identity.User;
import com.vince.pos.identity.UserRepository;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StockAdjustmentServiceTest {

    @Mock private StockAdjustmentRepository stockAdjustmentRepository;
    @Mock private ProductBatchRepository productBatchRepository;
    @Mock private ProductRepository productRepository;
    @Mock private InventoryMovementRepository inventoryMovementRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuditService auditService;
    @InjectMocks private StockAdjustmentService service;

    @AfterEach
    void logOut() {
        SecurityContextHolder.clearContext();
    }

    private StockAdjustmentRequestDTO request(Long batchId, int change, AdjustmentReason reason, String note) {
        StockAdjustmentRequestDTO dto = new StockAdjustmentRequestDTO();
        dto.setBatchId(batchId);
        dto.setQuantityChange(change);
        dto.setReason(reason);
        dto.setNote(note);
        return dto;
    }

    private ProductBatch givenABatch(int remaining, int productStock) {
        Product product = new Product();
        product.setName("Panadol");
        product.setStock(productStock);
        ProductBatch batch = new ProductBatch();
        batch.setId(7L);
        batch.setProduct(product);
        batch.setQuantityRemaining(remaining);
        when(productBatchRepository.findById(7L)).thenReturn(Optional.of(batch));
        return batch;
    }

    private User givenJaneIsLoggedIn() {
        User jane = new User();
        jane.setUsername("jane");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("jane", "x", AuthorityUtils.NO_AUTHORITIES));
        when(userRepository.findByUsername("jane")).thenReturn(Optional.of(jane));
        return jane;
    }

    private void givenSavingAssignsAnId() {
        when(stockAdjustmentRepository.save(any(StockAdjustment.class))).thenAnswer(i -> {
            StockAdjustment saved = i.getArgument(0);
            saved.setId(99L);
            return saved;
        });
    }

    @Test
    void aWriteOffReducesTheBatchAndTheProductStock() {
        ProductBatch batch = givenABatch(20, 50);
        givenJaneIsLoggedIn();
        givenSavingAssignsAnId();

        service.adjust(request(7L, -5, AdjustmentReason.DAMAGED, null));

        assertThat(batch.getQuantityRemaining()).isEqualTo(15);
        assertThat(batch.getProduct().getStock()).isEqualTo(45);
        verify(productBatchRepository).save(batch);
        verify(productRepository).save(batch.getProduct());
    }

    @Test
    void aCountCorrectionCanAddStock() {
        ProductBatch batch = givenABatch(20, 50);
        givenJaneIsLoggedIn();
        givenSavingAssignsAnId();

        service.adjust(request(7L, 4, AdjustmentReason.COUNT_CORRECTION, null));

        assertThat(batch.getQuantityRemaining()).isEqualTo(24);
        assertThat(batch.getProduct().getStock()).isEqualTo(54);
    }

    @Test
    void theLedgerGetsAnAdjustmentMovement() {
        ProductBatch batch = givenABatch(20, 50);
        givenJaneIsLoggedIn();
        givenSavingAssignsAnId();

        service.adjust(request(7L, -5, AdjustmentReason.DAMAGED, "dropped"));

        ArgumentCaptor<InventoryMovement> movement = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(inventoryMovementRepository).save(movement.capture());
        assertThat(movement.getValue().getMovementType()).isEqualTo(MovementType.ADJUSTMENT);
        assertThat(movement.getValue().getQuantityChange()).isEqualTo(-5);
        assertThat(movement.getValue().getBatch()).isSameAs(batch);
        assertThat(movement.getValue().getReferenceType()).isEqualTo("STOCK_ADJUSTMENT");
        assertThat(movement.getValue().getReferenceId()).isEqualTo(99L);
        assertThat(movement.getValue().getUser().getUsername()).isEqualTo("jane");
    }

    @Test
    void whoAndWhenAreSetByTheServer() {
        givenABatch(20, 50);
        User jane = givenJaneIsLoggedIn();
        givenSavingAssignsAnId();

        service.adjust(request(7L, -5, AdjustmentReason.LOST, null));

        ArgumentCaptor<StockAdjustment> saved = ArgumentCaptor.forClass(StockAdjustment.class);
        verify(stockAdjustmentRepository).save(saved.capture());
        assertThat(saved.getValue().getUser()).isSameAs(jane);
        assertThat(saved.getValue().getDate()).isNotNull();
        assertThat(saved.getValue().getReason()).isEqualTo("LOST");
    }

    @Test
    void everyAdjustmentIsAudited() {
        givenABatch(20, 50);
        givenJaneIsLoggedIn();
        givenSavingAssignsAnId();

        service.adjust(request(7L, -5, AdjustmentReason.EXPIRED, null));

        verify(auditService).record(eq(AuditAction.STOCK_ADJUSTED), any(), eq(99L), any(), any());
    }

    @Test
    void youCannotRemoveMoreThanTheBatchHasAndNothingChanges() {
        givenABatch(3, 50);

        assertThatThrownBy(() -> service.adjust(request(7L, -5, AdjustmentReason.DAMAGED, null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Only 3 left");

        verify(productBatchRepository, never()).save(any());
        verify(stockAdjustmentRepository, never()).save(any());
        verifyNoInteractions(inventoryMovementRepository, auditService);
    }

    @Test
    void aWriteOffReasonCannotAddStock() {
        assertThatThrownBy(() -> service.adjust(request(7L, 5, AdjustmentReason.DAMAGED, null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("can only remove");
        verifyNoInteractions(productBatchRepository);
    }

    @Test
    void foundStockCannotRemoveStock() {
        assertThatThrownBy(() -> service.adjust(request(7L, -2, AdjustmentReason.FOUND, null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("can only add");
    }

    @Test
    void otherNeedsANote() {
        assertThatThrownBy(() -> service.adjust(request(7L, -1, AdjustmentReason.OTHER, "  ")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("note is required");
    }

    @Test
    void aZeroChangeIsRefused() {
        assertThatThrownBy(() -> service.adjust(request(7L, 0, AdjustmentReason.COUNT_CORRECTION, null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("cannot be zero");
    }

    @Test
    void aReasonIsRequired() {
        assertThatThrownBy(() -> service.adjust(request(7L, -1, null, null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("reason");
    }

    @Test
    void anUnknownBatchIsRefused() {
        when(productBatchRepository.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.adjust(request(7L, -1, AdjustmentReason.DAMAGED, null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Unknown batch");
    }

    @Test
    void withNoLoggedInUserNothingIsChanged() {
        givenABatch(20, 50);   // no login set up

        assertThatThrownBy(() -> service.adjust(request(7L, -5, AdjustmentReason.DAMAGED, null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("logged in");
        verify(productBatchRepository, never()).save(any());
        verify(stockAdjustmentRepository, never()).save(any());
    }
}