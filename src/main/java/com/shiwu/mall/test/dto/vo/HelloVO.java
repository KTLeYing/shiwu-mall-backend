package com.shiwu.mall.test.dto.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 承载 Hello 接口返回的问候信息
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class HelloVO {

    /**
     * 首次前后端联调返回的问候信息
     */
    private String message;
}
