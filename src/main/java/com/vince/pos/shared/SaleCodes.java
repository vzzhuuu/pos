package com.vince.pos.shared;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Sale code rules that don't need the database. */
public final class SaleCodes {

    private static final Pattern REVISION = Pattern.compile("^(.+)-R(\\d+)$");

    private SaleCodes() {
    }

    /**
     * The code for a corrected sale: the printed number plus a revision.
     * 20261209-0001 becomes 20261209-0001-R1, and 20261209-0001-R1 becomes 20261209-0001-R2.
     */
    public static String nextRevision(String code) {
        Matcher matcher = REVISION.matcher(code);
        if (matcher.matches()) {
            return matcher.group(1) + "-R" + (Integer.parseInt(matcher.group(2)) + 1);
        }
        return code + "-R1";
    }
}