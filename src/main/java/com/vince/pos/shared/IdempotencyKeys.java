package com.vince.pos.shared;

import com.vince.pos.shared.exception.ValidationException;

public final class IdempotencyKeys {
    private IdempotencyKeys() {}

    // Blank means "no key" (old clients, seeders, edits); anything over 64 characters is refused
    public static String clean(String key) {
        if (key == null || key.isBlank()) return null;
        String trimmed = key.trim();
        if (trimmed.length() > 64) throw new ValidationException("Invalid request key");
        return trimmed;
    }
}