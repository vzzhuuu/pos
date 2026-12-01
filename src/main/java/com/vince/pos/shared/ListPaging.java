package com.vince.pos.shared;

import com.vince.pos.shared.exception.ValidationException;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

public final class ListPaging {
    private ListPaging() {}

    public static final int MAX_PAGE_SIZE = 100;

    // A month filter ("2026-11") turned into the moments it covers. Blank means no date limit at all.
    public record MonthRange(boolean unbounded, LocalDateTime from, LocalDateTime to) {}

    public static MonthRange month(String month) {
        if (month == null || month.isBlank()) {
            return new MonthRange(true, LocalDateTime.of(1900, 1, 1, 0, 0), LocalDateTime.of(3000, 1, 1, 0, 0));
        }
        try {
            YearMonth ym = YearMonth.parse(month.trim());
            return new MonthRange(false, ym.atDay(1).atStartOfDay(), ym.plusMonths(1).atDay(1).atStartOfDay());
        } catch (DateTimeParseException e) {
            throw new ValidationException("Month must look like 2026-11");
        }
    }

    public static PageRequest page(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
    }

    // Search text as the queries expect it: never null, lower case
    public static String text(String text) {
        return text == null ? "" : text.trim().toLowerCase();
    }
}