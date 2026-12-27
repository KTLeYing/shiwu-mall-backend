package com.shiwu.mall.order.dto.vo;

import lombok.Data;

/**
 * 可由客户端以 UTF-8 保存的订单 CSV
 */
@Data
public class OrderExportVO {

    /**
     * 下载文件名
     */
    private String fileName;

    /**
     * 含 UTF-8 BOM 的 CSV 正文
     */
    private String content;
}
