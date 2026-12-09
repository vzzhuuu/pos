package com.vince.pos.sales;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.security.ApprovalDTO;
import com.vince.pos.security.ApprovalService;
import com.vince.pos.identity.Permission;
import com.vince.pos.salesrules.NegativeStockOverrideService;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class NegativeStockOverrideServiceTest {

    @Mock ApprovalService approvalService;
    @Mock AuditService auditService;
    @InjectMocks
    NegativeStockOverrideService service;

    @Test
    void aReasonIsRequiredAndNoApprovalIsAskedWithoutOne() {
        assertThatThrownBy(() -> service.authorise(null, "  "))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("reason");

        verifyNoInteractions(approvalService);
    }

    @Test
    void theApprovalIsCheckedForTheNegativeStockPermission() {
        ApprovalDTO approval = new ApprovalDTO();

        service.authorise(approval, "purchase not entered yet");

        verify(approvalService).authorise(Permission.OVERRIDE_NEGATIVE_STOCK, approval);
    }

    @Test
    void theOverrideIsWrittenToTheAuditLog() {
        service.record(5L, "purchase not entered yet", "Panadol: need 12, only 7 available");

        verify(auditService).record(AuditAction.NEGATIVE_STOCK_OVERRIDE, "Sale", 5L,
                "purchase not entered yet", "Panadol: need 12, only 7 available");
    }
}