package com.vince.pos.payments.supplierpayments;

import com.vince.pos.security.ApprovalDTO;

/** Why a supplier payment is being voided, and the manager's approval when the user needs one. */
public record VoidSupplierPaymentRequestDTO(String reason, ApprovalDTO approval) {
}