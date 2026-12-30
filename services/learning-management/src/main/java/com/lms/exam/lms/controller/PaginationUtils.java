package com.lms.exam.lms.controller;

import com.lms.exam.lms.exception.LmsApiException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

final class PaginationUtils {
    private PaginationUtils() {}

    static Pageable page(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw LmsApiException.badRequest("page must be >= 0 and size must be from 1 to 100");
        }
        return PageRequest.of(page, size);
    }
}
