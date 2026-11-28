package com.vince.pos.shared;

import java.security.SecureRandom;

// Random passwords and PINs for seeded accounts, so no default password ever ships.
public final class RandomSecret {

    private static final SecureRandom RANDOM = new SecureRandom();
    // no 0/O/1/l/I so a printed password is easy to read
    private static final String ALPHABET = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private RandomSecret() {
    }

    public static String password() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 14; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    public static String pin() {
        return String.format("%04d", RANDOM.nextInt(10000));
    }
}
