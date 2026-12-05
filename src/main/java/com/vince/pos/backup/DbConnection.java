package com.vince.pos.backup;

import com.vince.pos.shared.exception.ValidationException;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Where the database is, taken from the same URL the app itself connects with
record DbConnection(String host, int port, String database) {

    private static final Pattern URL = Pattern.compile("^jdbc:postgresql://([^:/?]+)(?::(\\d+))?/([^?]+)");

    static DbConnection parse(String jdbcUrl) {
        Matcher m = URL.matcher(jdbcUrl == null ? "" : jdbcUrl.trim());
        if (!m.find()) {
            throw new ValidationException("Backups need a database address like jdbc:postgresql://localhost:5432/pos");
        }
        int port = m.group(2) == null ? 5432 : Integer.parseInt(m.group(2));
        return new DbConnection(m.group(1), port, m.group(3));
    }
}
