package com.shiwu.mall.review.service;

import com.shiwu.mall.common.exception.BusinessException;
import com.shiwu.mall.review.dto.request.ReviewQueryRequest;
import com.shiwu.mall.review.dto.vo.ReviewVO;
import com.shiwu.mall.review.enums.ReviewStatusEnum;
import com.shiwu.mall.review.exception.ReviewErrorCode;

/**
 * 评价服务层参数和状态说明边界
 */
final class ReviewValidation {

    private ReviewValidation() {
    }

    static void id(String id) {
        if (id == null || !id.matches("[1-9][0-9]{0,18}")) {
            invalid();
        }
        try {
            Long.parseLong(id);
        } catch (NumberFormatException exception) {
            invalid();
        }
    }

    static String text(String text, int maximum) {
        if (text == null || text.trim().isEmpty() || text.trim().length() > maximum) {
            invalid();
        }
        return text.trim();
    }

    static void page(ReviewQueryRequest input) {
        if (input == null || input.getPage() == null || input.getPage() < 1 || input.getPage() > 1000000
                || input.getPageSize() == null || input.getPageSize() < 1 || input.getPageSize() > 100
                || (input.getKeyword() != null && input.getKeyword().length() > 128)
                || (input.getStatus() != null && !input.getStatus().isEmpty() && !validStatus(input.getStatus()))) {
            invalid();
        }
    }

    static boolean validStatus(String status) {
        return ReviewStatusEnum.VISIBLE.getCode().equals(status) || ReviewStatusEnum.HIDDEN.getCode().equals(status);
    }

    static void decorate(ReviewVO reviewVO) {
        reviewVO.setStatusDesc("未知状态");
        for (ReviewStatusEnum status : ReviewStatusEnum.values()) {
            if (status.getCode().equals(reviewVO.getStatus())) {
                reviewVO.setStatusDesc(status.getDesc());
                return;
            }
        }
    }

    static void invalid() {
        throw new BusinessException(ReviewErrorCode.INVALID_REQUEST);
    }
}
