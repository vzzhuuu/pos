package com.vince.pos.shared.exception;

// A wrong or unusable manager approval (unknown user, wrong PIN, locked out, not allowed).
// Still a ValidationException (400); the code lets the browser ask for the PIN again.
public class ApprovalFailedException extends ValidationException {
    public ApprovalFailedException(String message) {
        super(message);
    }
}