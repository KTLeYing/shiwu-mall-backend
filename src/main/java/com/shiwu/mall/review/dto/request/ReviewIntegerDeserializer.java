package com.shiwu.mall.review.dto.request;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/**
 * 评分和版本只接受JSON整数，防止默认浮点截断改变请求语义
 */
public class ReviewIntegerDeserializer extends ValueDeserializer<Integer> {

    /**
     * 拒绝浮点字符串与布尔值，由全局协议边界返回参数错误
     */
    @Override
    public Integer deserialize(JsonParser parser, DeserializationContext context) {
        if (parser.currentToken() != JsonToken.VALUE_NUMBER_INT) {
            return context.reportInputMismatch(Integer.class, "参数必须为整数");
        }
        return parser.getIntValue();
    }
}
