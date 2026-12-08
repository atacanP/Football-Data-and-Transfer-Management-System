package com.transfermarkt.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight generic pagination container for server-side SQL LIMIT/OFFSET pagination.
 */
public record PageResult<T>(
        List<T> items,
        int page,
        int size,
        long totalItems,
        int totalPages
) {

    public static int sanitizeSize(Integer size, int defaultSize) {
        int s = size != null ? size : defaultSize;
        if (s < 10) {
            return 10;
        }
        if (s > 100) {
            return 100;
        }
        return s;
    }

    public static int computeTotalPages(long totalItems, int size) {
        if (totalItems <= 0) {
            return 1;
        }
        return (int) Math.ceil((double) totalItems / size);
    }

    public static int clampPage(Integer page, int totalPages) {
        int p = page != null ? page : 1;
        if (p < 1) {
            return 1;
        }
        if (p > totalPages) {
            return totalPages;
        }
        return p;
    }

    public boolean hasPrevious() {
        return page > 1;
    }

    public boolean hasNext() {
        return page < totalPages;
    }

    public long startItem() {
        if (totalItems == 0 || items.isEmpty()) {
            return 0;
        }
        return (long) (page - 1) * size + 1;
    }

    public long endItem() {
        if (totalItems == 0 || items.isEmpty()) {
            return 0;
        }
        return Math.min((long) page * size, totalItems);
    }

    /**
     * Returns a windowed list of 1-based page numbers with {@code null} representing an ellipsis ("...").
     */
    public List<Integer> pageNumbers() {
        List<Integer> result = new ArrayList<>();
        if (totalPages <= 7) {
            for (int i = 1; i <= totalPages; i++) {
                result.add(i);
            }
            return result;
        }
        result.add(1);
        int windowStart = Math.max(2, page - 2);
        int windowEnd = Math.min(totalPages - 1, page + 2);
        if (windowStart > 2) {
            result.add(null);
        }
        for (int i = windowStart; i <= windowEnd; i++) {
            result.add(i);
        }
        if (windowEnd < totalPages - 1) {
            result.add(null);
        }
        result.add(totalPages);
        return result;
    }
}
