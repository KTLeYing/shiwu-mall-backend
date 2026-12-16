package com.shiwu.mall.test.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 承载 Hello 接口返回的问候信息
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class HelloResponse {

    private String message;
}
