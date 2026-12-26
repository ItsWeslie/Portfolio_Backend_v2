package com.weslie.portfolio.validation;

import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

public final class PageValidator {

    private PageValidator() {}

    public static PageRequest request(int page, int size, Sort sort) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {

            throw new ApiException(
                    ErrorCode.BAD_REQUEST,
                    "Invalid page or size (size must be between 1 and 100)");

        }
        return PageRequest.of(page, size, sort);
    }
}
