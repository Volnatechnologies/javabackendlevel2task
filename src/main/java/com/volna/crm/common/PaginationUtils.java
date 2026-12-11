package com.volna.crm.common;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class PaginationUtils {

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    private PaginationUtils() {
    }

    public static Pageable sanitize(
            Pageable pageable,
            Sort defaultSort,
            Set<String> allowedSortFields,
            Sort.Direction tieBreakerDirection
    ) {
        int page = Math.max(pageable.getPageNumber(), 0);
        int rawSize = pageable.getPageSize();
        int boundedSize = rawSize < 1 ? DEFAULT_PAGE_SIZE : Math.min(rawSize, MAX_PAGE_SIZE);

        Sort requestedSort = pageable.getSort();
        Sort effectiveSort = (requestedSort == null || requestedSort.isUnsorted())
                ? defaultSort
                : validateSort(requestedSort, allowedSortFields);

        Sort withTieBreaker = appendIdTieBreaker(effectiveSort, tieBreakerDirection);
        return PageRequest.of(page, boundedSize, withTieBreaker);
    }

    private static Sort validateSort(Sort sort, Set<String> allowedSortFields) {
        List<Sort.Order> orders = new ArrayList<>();
        for (Sort.Order order : sort) {
            if (!allowedSortFields.contains(order.getProperty())) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Unsupported sort field: " + order.getProperty()
                );
            }
            orders.add(order);
        }
        return Sort.by(orders);
    }

    private static Sort appendIdTieBreaker(Sort sort, Sort.Direction direction) {
        boolean hasId = sort.stream().anyMatch(order -> "id".equals(order.getProperty()));
        if (hasId) {
            return sort;
        }
        return sort.and(Sort.by(direction, "id"));
    }
}