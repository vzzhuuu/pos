package com.vince.pos.shared;

import org.springframework.data.domain.Page;

import java.util.List;

// What every paged list endpoint returns: one page of rows plus enough to draw "Page 3 of 40"
public record PageResponse<T>(List<T> content, long totalElements, int totalPages, int page, int size) {
    public static <T> PageResponse<T> of(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getTotalElements(), page.getTotalPages(),
                page.getNumber(), page.getSize());
    }
}