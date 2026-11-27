package com.vince.pos.shared.exception;

import org.springframework.security.access.AccessDeniedException;

// Thrown when an action needs a manager's approval and none was supplied.
// It is still an AccessDeniedException (still a 403), so existing checks keep working.
public class ApprovalRequiredException extends AccessDeniedException {
    public ApprovalRequiredException(String message) {
        super(message);
    }
}