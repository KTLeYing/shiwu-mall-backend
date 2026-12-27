package com.shiwu.mall.review.dto.request;

/**
 * 公开商品评价分页默认每页五条，复用服务端分页校验
 */
public class PublicReviewQueryRequest extends ReviewQueryRequest {

    /**
     * 公开页面使用五条默认分页，与本人和后台列表区分
     */
    public PublicReviewQueryRequest() {
        setPageSize(5);
    }
}
