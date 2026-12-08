package com.leisurebook.common;

import org.springframework.data.domain.Page;

import java.util.List;

// One page of a list, for example GET /api/v1/me/orders?page=0&size=10
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
