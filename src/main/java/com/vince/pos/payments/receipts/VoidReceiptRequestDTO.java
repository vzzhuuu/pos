package com.vince.pos.payments.receipts;

import com.vince.pos.security.ApprovalDTO;

/** Why a receipt is being voided, and the manager's approval when the user needs one. */
public record VoidReceiptRequestDTO(String reason, ApprovalDTO approval) {
}
