package com.jobassistant.dto;

import java.util.List;

public record JobSearchPage<T>(List<T> items, long totalElements, boolean hasNext) {
    public static final int MAX_OFFSET = 100_000;

    public static void validateWindow(int offset, int limit) {
        if (offset < 0 || offset > MAX_OFFSET || limit < 1 || limit > 100) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,
                "Offset must be between 0 and " + MAX_OFFSET + " and limit must be between 1 and 100");
        }
    }

    public static <T> JobSearchPage<T> atOffset(List<T> items, long total, int offset) {
        long next = (long) offset + items.size();
        return new JobSearchPage<>(items, total, !items.isEmpty() && next < total && next <= MAX_OFFSET);
    }
}
